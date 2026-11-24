import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * BankCost - cost-based, risk-based loan pricing for informal workers.
 *
 * "Banks say no payslip, no loan. We say show us how you earn,
 * we will price your loan fairly."
 *
 * Features:
 * - Applicants: Create, Replace, Update, Delete
 * - Loan quotes: Create, Replace, Update, Delete (+ approve and repay)
 * - Accounts: Deposit, Withdraw, Transfer
 * - Printable statements (console + saved .txt file)
 */
public class BankCost {

    // ===================== SETTINGS =====================
    static final double ADMIN_COST = 500; // fixed admin + collection cost per loan
    static final double PROFIT_MARGIN = 0.10; // lender profit on total cost
    static final double MAX_REPAYMENT_SHARE = 0.35; // monthly repayment <= 35% of avg income
    static final int MIN_MONTHS_OF_DATA = 3;
    static final int MAX_TERM_MONTHS = 60;

    // ===================== HELPERS =====================
    static BigDecimal bd(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }

    static double round2(double v) {
        return bd(v).doubleValue();
    }

    static String money(BigDecimal v) {
        return "R" + String.format(Locale.US, "%,.2f", v);
    }

    static String money(double v) {
        return money(bd(v));
    }

    static String signed(BigDecimal v) {
        return (v.signum() < 0 ? "-" : "+") + money(v.abs());
    }

    static void checkPositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero.");
        }
    }

    static String requireText(String s, String field) {
        if (s == null || s.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " cannot be empty.");
        }
        return s.trim();
    }

    // ===================== MODELS =====================
    static int nextTxId = 1;
    static int nextApplicantId = 1;
    static int nextLoanId = 1;
    static int nextAccountNo = 1;

    static class Transaction {
        final int id;
        final LocalDateTime time = LocalDateTime.now();
        final String type;
        final BigDecimal amount; // positive = money in, negative = money out
        final BigDecimal balanceAfter;
        final String note;

        Transaction(int id, String type, BigDecimal amount, BigDecimal balanceAfter, String note) {
            this.id = id;
            this.type = type;
            this.amount = amount;
            this.balanceAfter = balanceAfter;
            this.note = note;
        }
    }

    static class Account {
        final String number;
        BigDecimal balance = bd(0);
        final List<Transaction> history = new ArrayList<>();

        Account(String number) {
            this.number = number;
        }

        void credit(String type, BigDecimal amt, String note) {
            checkPositive(amt);
            balance = balance.add(amt);
            history.add(new Transaction(nextTxId++, type, amt, balance, note));
        }

        void debit(String type, BigDecimal amt, String note) {
            checkPositive(amt);
            if (amt.compareTo(balance) > 0) {
                throw new IllegalStateException("Insufficient funds. Balance is " + money(balance) + ".");
            }
            balance = balance.subtract(amt);
            history.add(new Transaction(nextTxId++, type, amt.negate(), balance, note));
        }

        void deposit(BigDecimal amt, String note) {
            credit("DEPOSIT", amt, note);
        }

        void withdraw(BigDecimal amt, String note) {
            debit("WITHDRAWAL", amt, note);
        }

        static void transfer(Account from, Account to, BigDecimal amt) {
            checkPositive(amt);
            if (from == to) {
                throw new IllegalArgumentException("Cannot transfer to the same account.");
            }
            from.debit("TRANSFER OUT", amt, "To " + to.number);
            to.credit("TRANSFER IN", amt, "From " + from.number);
        }
    }

    static class Applicant {
        final int id;
        final String name;
        final String phone;
        final String occupation;
        final double[] cashFlow; // monthly income from bank / mobile money history
        final Account account;

        Applicant(int id, String name, String phone, String occupation, double[] cashFlow, Account account) {
            this.id = id;
            this.name = name;
            this.phone = phone;
            this.occupation = occupation;
            this.cashFlow = cashFlow;
            this.account = account;
        }
    }

    static class Loan {
        final int id;
        final int applicantId;
        double amount;
        int months;
        double costOfFundsRate; // annual, e.g. 0.10

        double avgIncome, riskRate, fundingCost, riskCost, adminCost, profit, totalToRepay, monthly;
        String status = "QUOTED"; // QUOTED, DECLINED, ACTIVE, PAID
        String note = "";
        int paidInstalments = 0;
        BigDecimal paid = bd(0);

        Loan(int id, int applicantId, double amount, int months, double costOfFundsRate) {
            if (amount <= 0)
                throw new IllegalArgumentException("Loan amount must be greater than zero.");
            if (months < 1 || months > MAX_TERM_MONTHS)
                throw new IllegalArgumentException("Term must be between 1 and " + MAX_TERM_MONTHS + " months.");
            if (costOfFundsRate < 0 || costOfFundsRate > 1)
                throw new IllegalArgumentException("Cost of funds must be between 0% and 100%.");
            this.id = id;
            this.applicantId = applicantId;
            this.amount = amount;
            this.months = months;
            this.costOfFundsRate = costOfFundsRate;
        }
    }

    // ===================== STORES =====================
    static final Map<Integer, Applicant> applicants = new LinkedHashMap<>();
    static final Map<Integer, Loan> loans = new LinkedHashMap<>();

    static Applicant applicant(int id) {
        Applicant a = applicants.get(id);
        if (a == null)
            throw new IllegalArgumentException("No applicant with ID " + id + ".");
        return a;
    }

    static Loan loan(int id) {
        Loan l = loans.get(id);
        if (l == null)
            throw new IllegalArgumentException("No loan with ID " + id + ".");
        return l;
    }

    // ===================== PRICING ENGINE =====================

    // 1. Funding cost: interest the lender pays on a balance that shrinks every
    // month
    static double fundingCost(double loanAmount, double annualRate, int months) {
        if (annualRate == 0)
            return 0;
        double r = annualRate / 12;
        double payment = loanAmount * r / (1 - Math.pow(1 + r, -months));
        return payment * months - loanAmount;
    }

    static void validateCashFlow(double[] m) {
        if (m == null || m.length < MIN_MONTHS_OF_DATA) {
            throw new IllegalArgumentException("Need at least " + MIN_MONTHS_OF_DATA + " months of cash flow.");
        }
        for (double x : m) {
            if (x < 0)
                throw new IllegalArgumentException("Income cannot be negative.");
        }
    }

    static double average(double[] m) {
        double sum = 0;
        for (double x : m)
            sum += x;
        return sum / m.length;
    }

    static double stdDev(double[] m) {
        double avg = average(m);
        double sumSq = 0;
        for (double x : m)
            sumSq += (x - avg) * (x - avg);
        return Math.sqrt(sumSq / m.length);
    }

    // 2. Risk from cash flow: coefficient of variation (std dev / average)
    static double riskRate(double[] m) {
        validateCashFlow(m);
        double avg = average(m);
        if (avg <= 0)
            return 1.0; // no income = decline
        double cv = stdDev(m) / avg;
        if (cv < 0.25)
            return 0.05; // stable
        if (cv < 0.50)
            return 0.10; // medium
        return 0.15; // volatile
    }

    // 3. Full quote: funding + risk + admin + profit, then affordability check
    static void price(Loan l, Applicant a) {
        l.avgIncome = average(a.cashFlow);
        l.riskRate = riskRate(a.cashFlow);
        l.fundingCost = round2(fundingCost(l.amount, l.costOfFundsRate, l.months));
        l.riskCost = round2(l.amount * l.riskRate);
        l.adminCost = ADMIN_COST;
        double totalCost = l.fundingCost + l.riskCost + l.adminCost;
        l.profit = round2(totalCost * PROFIT_MARGIN);
        l.totalToRepay = round2(l.amount + totalCost + l.profit);
        l.monthly = round2(l.totalToRepay / l.months);

        if (l.avgIncome <= 0) {
            l.status = "DECLINED";
            l.note = "No income found in cash flow history.";
        } else if (l.monthly > l.avgIncome * MAX_REPAYMENT_SHARE) {
            l.status = "DECLINED";
            l.note = "Repayment is more than " + (int) (MAX_REPAYMENT_SHARE * 100) + "% of average income.";
        } else {
            l.status = "QUOTED";
            l.note = "Affordable.";
        }
    }

    // Instead of just saying no, find a longer term that works
    static int suggestTerm(Loan l, Applicant a) {
        for (int m = l.months + 1; m <= MAX_TERM_MONTHS; m++) {
            Loan temp = new Loan(0, l.applicantId, l.amount, m, l.costOfFundsRate);
            price(temp, a);
            if (temp.status.equals("QUOTED"))
                return m;
        }
        return -1;
    }

    static void printQuote(Loan l) {
        Applicant a = applicant(l.applicantId);
        System.out.println("\n--- BankCost Quote #" + l.id + " ---");
        System.out.println("Applicant:        " + a.name + " (" + a.occupation + ")");
        System.out.println("Average income:   " + money(l.avgIncome) + " / month");
        System.out.println("Loan amount:      " + money(l.amount));
        System.out.println("Term:             " + l.months + " months");
        System.out.println(
                "Cost of funds:    " + String.format(Locale.US, "%.1f", l.costOfFundsRate * 100) + "% per year");
        System.out.println("Funding cost:     " + money(l.fundingCost));
        System.out.println("Risk rate:        " + String.format(Locale.US, "%.0f", l.riskRate * 100) + "%  ->  "
                + money(l.riskCost));
        System.out.println("Admin cost:       " + money(l.adminCost));
        System.out.println("Profit margin:    " + money(l.profit));
        System.out.println("Total to repay:   " + money(l.totalToRepay));
        System.out.println("Monthly payment:  " + money(l.monthly));
        System.out.println("Status:           " + l.status + " - " + l.note);
        if (l.status.equals("DECLINED") && l.avgIncome > 0) {
            int t = suggestTerm(l, a);
            if (t > 0)
                System.out.println("Suggestion:       Try a term of " + t + " months instead.");
            else
                System.out.println("Suggestion:       Try a smaller loan amount.");
        }
    }

    // ===================== STATEMENT =====================
    static String buildStatement(Applicant a) {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        String line = "================================================================================";
        StringBuilder sb = new StringBuilder();
        sb.append(line).append("\n");
        sb.append("                          BANKCOST ACCOUNT STATEMENT\n");
        sb.append(line).append("\n");
        sb.append("Name:        ").append(a.name).append("\n");
        sb.append("Occupation:  ").append(a.occupation).append("\n");
        sb.append("Account No:  ").append(a.account.number).append("\n");
        sb.append("Generated:   ").append(LocalDateTime.now().format(f)).append("\n");
        sb.append(line).append("\n");
        sb.append(String.format("%-16s %-13s %-22s %12s %12s%n", "Date", "Type", "Note", "Amount", "Balance"));
        sb.append("--------------------------------------------------------------------------------\n");

        BigDecimal in = bd(0), out = bd(0);
        for (Transaction t : a.account.history) {
            String note = t.note.length() > 22 ? t.note.substring(0, 22) : t.note;
            sb.append(String.format("%-16s %-13s %-22s %12s %12s%n",
                    t.time.format(f), t.type, note, signed(t.amount), money(t.balanceAfter)));
            if (t.amount.signum() > 0)
                in = in.add(t.amount);
            else
                out = out.add(t.amount.abs());
        }
        if (a.account.history.isEmpty())
            sb.append("No transactions yet.\n");

        sb.append("--------------------------------------------------------------------------------\n");
        sb.append("Total in:         ").append(money(in)).append("\n");
        sb.append("Total out:        ").append(money(out)).append("\n");
        sb.append("Closing balance:  ").append(money(a.account.balance)).append("\n");
        sb.append(line).append("\n");
        return sb.toString();
    }

    static void printStatement(Applicant a) {
        String text = buildStatement(a);
        System.out.println("\n" + text);
        String file = "statement_" + a.account.number + ".txt";
        try {
            Files.write(Paths.get(file), text.getBytes("UTF-8"));
            System.out.println("Statement saved to " + file + " (ready to print).");
        } catch (IOException e) {
            System.out.println("Could not save statement file: " + e.getMessage());
        }
    }

    // ===================== INPUT HELPERS =====================
    static final Scanner in = new Scanner(System.in);

    static String readLine(String prompt) {
        System.out.print(prompt);
        if (!in.hasNextLine()) {
            System.out.println("\nInput closed. Goodbye.");
            System.exit(0);
        }
        return in.nextLine().trim();
    }

    static int readInt(String prompt) {
        while (true) {
            try {
                return Integer.parseInt(readLine(prompt));
            } catch (NumberFormatException e) {
                System.out.println("Please enter a whole number.");
            }
        }
    }

    static double readDouble(String prompt) {
        while (true) {
            try {
                return Double.parseDouble(readLine(prompt));
            } catch (NumberFormatException e) {
                System.out.println("Please enter a number.");
            }
        }
    }

    static BigDecimal readMoney(String prompt) {
        return bd(readDouble(prompt));
    }

    static double[] readCashFlow() {
        while (true) {
            try {
                String[] parts = readLine("Monthly income, comma separated (e.g. 5000,5200,4800,5100,4900,5300): ")
                        .split(",");
                double[] cf = new double[parts.length];
                for (int i = 0; i < parts.length; i++)
                    cf[i] = Double.parseDouble(parts[i].trim());
                validateCashFlow(cf);
                return cf;
            } catch (NumberFormatException e) {
                System.out.println("Use numbers separated by commas.");
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    static Account newAccount() {
        return new Account(String.format("BC%08d", nextAccountNo++));
    }

    // ===================== APPLICANTS: CRUD =====================
    static void createApplicant() {
        String name = requireText(readLine("Full name: "), "Name");
        String phone = requireText(readLine("Phone: "), "Phone");
        String job = requireText(readLine("Occupation (e.g. street vendor, taxi driver): "), "Occupation");
        double[] cf = readCashFlow();
        Applicant a = new Applicant(nextApplicantId++, name, phone, job, cf, newAccount());
        applicants.put(a.id, a);
        System.out.println("Created applicant #" + a.id + " with account " + a.account.number + ".");
    }

    // Replace = swap the whole record, keep the same ID and account
    static void replaceApplicant() {
        Applicant old = applicant(readInt("Applicant ID to replace: "));
        System.out.println("Enter ALL new details for " + old.name + ":");
        String name = requireText(readLine("Full name: "), "Name");
        String phone = requireText(readLine("Phone: "), "Phone");
        String job = requireText(readLine("Occupation: "), "Occupation");
        double[] cf = readCashFlow();
        applicants.put(old.id, new Applicant(old.id, name, phone, job, cf, old.account));
        System.out.println("Applicant #" + old.id + " replaced.");
    }

    // Update = change one field only
    static void updateApplicant() {
        Applicant a = applicant(readInt("Applicant ID to update: "));
        System.out.println("1. Name  2. Phone  3. Occupation  4. Cash flow");
        int c = readInt("Field to update: ");
        String name = a.name, phone = a.phone, job = a.occupation;
        double[] cf = a.cashFlow;
        switch (c) {
            case 1:
                name = requireText(readLine("New name: "), "Name");
                break;
            case 2:
                phone = requireText(readLine("New phone: "), "Phone");
                break;
            case 3:
                job = requireText(readLine("New occupation: "), "Occupation");
                break;
            case 4:
                cf = readCashFlow();
                break;
            default:
                throw new IllegalArgumentException("Invalid field.");
        }
        applicants.put(a.id, new Applicant(a.id, name, phone, job, cf, a.account));
        System.out.println("Applicant #" + a.id + " updated.");
    }

    static void deleteApplicant() {
        Applicant a = applicant(readInt("Applicant ID to delete: "));
        if (a.account.balance.signum() != 0) {
            throw new IllegalStateException("Account still has " + money(a.account.balance) + ". Withdraw it first.");
        }
        for (Loan l : loans.values()) {
            if (l.applicantId == a.id && l.status.equals("ACTIVE")) {
                throw new IllegalStateException("Applicant has an active loan (#" + l.id + ").");
            }
        }
        loans.values().removeIf(l -> l.applicantId == a.id);
        applicants.remove(a.id);
        System.out.println("Applicant #" + a.id + " deleted.");
    }

    static void listApplicants() {
        if (applicants.isEmpty()) {
            System.out.println("No applicants yet.");
            return;
        }
        System.out.println(
                String.format("%-4s %-20s %-18s %-12s %12s", "ID", "Name", "Occupation", "Account", "Balance"));
        for (Applicant a : applicants.values()) {
            System.out.println(String.format("%-4d %-20s %-18s %-12s %12s",
                    a.id, a.name, a.occupation, a.account.number, money(a.account.balance)));
        }
    }

    // ===================== ACCOUNTS =====================
    static void doDeposit() {
        Applicant a = applicant(readInt("Applicant ID: "));
        a.account.deposit(readMoney("Deposit amount: R"), "Cash deposit");
        System.out.println("Done. Balance: " + money(a.account.balance));
    }

    static void doWithdraw() {
        Applicant a = applicant(readInt("Applicant ID: "));
        a.account.withdraw(readMoney("Withdrawal amount: R"), "Cash withdrawal");
        System.out.println("Done. Balance: " + money(a.account.balance));
    }

    static void doTransfer() {
        Applicant from = applicant(readInt("FROM applicant ID: "));
        Applicant to = applicant(readInt("TO applicant ID: "));
        Account.transfer(from.account, to.account, readMoney("Transfer amount: R"));
        System.out.println("Done. " + from.name + ": " + money(from.account.balance)
                + " | " + to.name + ": " + money(to.account.balance));
    }

    static void doBalance() {
        Applicant a = applicant(readInt("Applicant ID: "));
        System.out.println(a.name + " (" + a.account.number + "): " + money(a.account.balance));
    }

    // ===================== LOANS: CRUD =====================
    static void createLoan() {
        Applicant a = applicant(readInt("Applicant ID: "));
        double amount = readDouble("Loan amount: R");
        int months = readInt("Term in months: ");
        double cof = readDouble("Cost of funds % per year (e.g. 10): ") / 100;
        Loan l = new Loan(nextLoanId++, a.id, amount, months, cof);
        price(l, a);
        loans.put(l.id, l);
        printQuote(l);
    }

    static void requireOpen(Loan l) {
        if (l.status.equals("ACTIVE") || l.status.equals("PAID")) {
            throw new IllegalStateException("Loan #" + l.id + " is " + l.status + " and can no longer be changed.");
        }
    }

    // Replace = whole new quote under the same loan ID
    static void replaceLoan() {
        Loan old = loan(readInt("Loan ID to replace: "));
        requireOpen(old);
        Applicant a = applicant(readInt("Applicant ID: "));
        double amount = readDouble("New loan amount: R");
        int months = readInt("New term in months: ");
        double cof = readDouble("New cost of funds % per year: ") / 100;
        Loan l = new Loan(old.id, a.id, amount, months, cof);
        price(l, a);
        loans.put(l.id, l);
        printQuote(l);
    }

    // Update = change one field and re-price
    static void updateLoan() {
        Loan l = loan(readInt("Loan ID to update: "));
        requireOpen(l);
        System.out.println("1. Amount  2. Term (months)  3. Cost of funds");
        int c = readInt("Field to update: ");
        double amount = l.amount, cof = l.costOfFundsRate;
        int months = l.months;
        switch (c) {
            case 1:
                amount = readDouble("New amount: R");
                break;
            case 2:
                months = readInt("New term in months: ");
                break;
            case 3:
                cof = readDouble("New cost of funds % per year: ") / 100;
                break;
            default:
                throw new IllegalArgumentException("Invalid field.");
        }
        Loan updated = new Loan(l.id, l.applicantId, amount, months, cof); // validates first
        price(updated, applicant(l.applicantId));
        loans.put(updated.id, updated);
        printQuote(updated);
    }

    static void deleteLoan() {
        Loan l = loan(readInt("Loan ID to delete: "));
        if (l.status.equals("ACTIVE")) {
            throw new IllegalStateException("Loan is active. Repay it first.");
        }
        loans.remove(l.id);
        System.out.println("Loan #" + l.id + " deleted.");
    }

    static void approveLoan() {
        Loan l = loan(readInt("Loan ID to approve: "));
        if (!l.status.equals("QUOTED")) {
            throw new IllegalStateException("Only affordable quotes can be approved. Status is " + l.status + ".");
        }
        Applicant a = applicant(l.applicantId);
        a.account.credit("LOAN PAYOUT", bd(l.amount), "Loan #" + l.id);
        l.status = "ACTIVE";
        System.out.println("Loan #" + l.id + " approved. " + money(l.amount) + " paid into " + a.account.number + ".");
    }

    static void repayInstalment() {
        Loan l = loan(readInt("Loan ID: "));
        if (!l.status.equals("ACTIVE")) {
            throw new IllegalStateException("Loan is not active.");
        }
        Applicant a = applicant(l.applicantId);
        // last instalment clears any rounding difference
        BigDecimal due = (l.paidInstalments == l.months - 1)
                ? bd(l.totalToRepay).subtract(l.paid)
                : bd(l.monthly);
        a.account.debit("LOAN REPAYMENT", due, "Loan #" + l.id + " (" + (l.paidInstalments + 1) + "/" + l.months + ")");
        l.paid = l.paid.add(due);
        l.paidInstalments++;
        if (l.paidInstalments == l.months)
            l.status = "PAID";
        System.out.println("Paid " + money(due) + ". Instalments: " + l.paidInstalments + "/" + l.months
                + ". Status: " + l.status);
    }

    static void listLoans() {
        if (loans.isEmpty()) {
            System.out.println("No loans yet.");
            return;
        }
        System.out.println(String.format("%-4s %-18s %12s %6s %12s %12s %-10s", "ID", "Applicant", "Amount", "Term",
                "Monthly", "Total", "Status"));
        for (Loan l : loans.values()) {
            System.out.println(String.format("%-4d %-18s %12s %6d %12s %12s %-10s",
                    l.id, applicant(l.applicantId).name, money(l.amount), l.months,
                    money(l.monthly), money(l.totalToRepay), l.status));
        }
    }

    static void showQuote() {
        printQuote(loan(readInt("Loan ID: ")));
    }

    // ===================== MENUS =====================
    static void applicantMenu() {
        while (true) {
            System.out.println("\n-- APPLICANTS --");
            System.out.println("1. Create   2. Replace   3. Update   4. Delete   5. List   0. Back");
            int c = readInt("Choose: ");
            if (c == 0)
                return;
            try {
                switch (c) {
                    case 1:
                        createApplicant();
                        break;
                    case 2:
                        replaceApplicant();
                        break;
                    case 3:
                        updateApplicant();
                        break;
                    case 4:
                        deleteApplicant();
                        break;
                    case 5:
                        listApplicants();
                        break;
                    default:
                        System.out.println("Invalid choice.");
                }
            } catch (RuntimeException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    static void accountMenu() {
        while (true) {
            System.out.println("\n-- ACCOUNTS --");
            System.out.println("1. Deposit   2. Withdraw   3. Transfer   4. Balance   0. Back");
            int c = readInt("Choose: ");
            if (c == 0)
                return;
            try {
                switch (c) {
                    case 1:
                        doDeposit();
                        break;
                    case 2:
                        doWithdraw();
                        break;
                    case 3:
                        doTransfer();
                        break;
                    case 4:
                        doBalance();
                        break;
                    default:
                        System.out.println("Invalid choice.");
                }
            } catch (RuntimeException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    static void loanMenu() {
        while (true) {
            System.out.println("\n-- LOANS --");
            System.out.println("1. Create quote   2. Replace   3. Update   4. Delete");
            System.out.println("5. Approve   6. Repay instalment   7. List   8. Show quote   0. Back");
            int c = readInt("Choose: ");
            if (c == 0)
                return;
            try {
                switch (c) {
                    case 1:
                        createLoan();
                        break;
                    case 2:
                        replaceLoan();
                        break;
                    case 3:
                        updateLoan();
                        break;
                    case 4:
                        deleteLoan();
                        break;
                    case 5:
                        approveLoan();
                        break;
                    case 6:
                        repayInstalment();
                        break;
                    case 7:
                        listLoans();
                        break;
                    case 8:
                        showQuote();
                        break;
                    default:
                        System.out.println("Invalid choice.");
                }
            } catch (RuntimeException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    static void seedDemoData() {
        Applicant a = new Applicant(nextApplicantId++, "Thabo Mokoena", "0821110001", "Street vendor",
                new double[] { 5000, 5000, 5000, 5000, 5000, 5000 }, newAccount());
        Applicant b = new Applicant(nextApplicantId++, "Lerato Dlamini", "0821110002", "Gig worker",
                new double[] { 8000, 2000, 8000, 1000, 9000, 2000 }, newAccount());
        Applicant c = new Applicant(nextApplicantId++, "Sipho Nkosi", "0821110003", "Taxi driver",
                new double[] { 4500, 5200, 4800, 5100, 4900, 5300 }, newAccount());
        applicants.put(a.id, a);
        applicants.put(b.id, b);
        applicants.put(c.id, c);
        a.account.deposit(bd(200), "Opening deposit");
        b.account.deposit(bd(200), "Opening deposit");
        c.account.deposit(bd(200), "Opening deposit");
    }

    public static void main(String[] args) {
        seedDemoData();
        System.out.println("BankCost: \"No payslip? Show us how you earn, we will price your loan fairly.\"");
        System.out.println("(3 demo applicants loaded: IDs 1, 2, 3)");
        while (true) {
            System.out.println("\n=== BANKCOST MAIN MENU ===");
            System.out.println("1. Applicants (Create / Replace / Update / Delete)");
            System.out.println("2. Accounts (Deposit / Withdraw / Transfer)");
            System.out.println("3. Loans (Create / Replace / Update / Delete)");
            System.out.println("4. Print statement");
            System.out.println("0. Exit");
            int c = readInt("Choose: ");
            switch (c) {
                case 1:
                    applicantMenu();
                    break;
                case 2:
                    accountMenu();
                    break;
                case 3:
                    loanMenu();
                    break;
                case 4:
                    try {
                        printStatement(applicant(readInt("Applicant ID: ")));
                    } catch (RuntimeException e) {
                        System.out.println("Error: " + e.getMessage());
                    }
                    break;
                case 0:
                    System.out.println("Goodbye.");
                    return;
                default:
                    System.out.println("Invalid choice.");
            }
        }
    }
}*