import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Scanner;

// ---------- HELPERS ----------
class Util {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    static String money(double value) {
        return String.format(Locale.US, "R%.2f", value);
    }

    static String now() {
        return LocalDateTime.now().format(TIME_FMT);
    }
}

// ---------- BANK PRODUCT (what a bank "posts", like a job posting) ----------
class BankProduct {
    static final String[] TYPES = {"Loan", "Credit Card", "Savings"};

    private final String bankName;
    private final String productName; // the product type: Loan / Credit Card / Savings
    private double interestRate;
    private double minSalary;
    private double maxAmount;
    private int minCreditScore;

    public BankProduct(String bankName, String productName, double interestRate,
                       double minSalary, double maxAmount, int minCreditScore) {
        if (bankName == null || bankName.trim().isEmpty()) {
            throw new IllegalArgumentException("Bank name is required");
        }
        String type = normalizeType(productName);
        if (type == null) {
            throw new IllegalArgumentException("Product type must be Loan, Credit Card or Savings");
        }
        this.bankName = bankName.trim();
        this.productName = type;
        setInterestRate(interestRate);
        setMinSalary(minSalary);
        setMaxAmount(maxAmount);
        setMinCreditScore(minCreditScore);
    }

    // Returns the proper type name, or null if the text is not a valid type
    static String normalizeType(String text) {
        if (text == null) return null;
        String cleaned = text.replace(" ", "");
        for (String type : TYPES) {
            if (cleaned.equalsIgnoreCase(type.replace(" ", ""))) {
                return type;
            }
        }
        return null;
    }

    public String getBankName() { return bankName; }
    public String getProductName() { return productName; }
    public double getInterestRate() { return interestRate; }
    public double getMinSalary() { return minSalary; }
    public double getMaxAmount() { return maxAmount; }
    public int getMinCreditScore() { return minCreditScore; }

    public void setInterestRate(double interestRate) {
        if (interestRate < 0 || interestRate > 100) {
            throw new IllegalArgumentException("Interest rate must be between 0 and 100");
        }
        this.interestRate = interestRate;
    }

    public void setMinSalary(double minSalary) {
        if (minSalary < 0) {
            throw new IllegalArgumentException("Minimum salary cannot be negative");
        }
        this.minSalary = minSalary;
    }

    public void setMaxAmount(double maxAmount) {
        if (maxAmount <= 0) {
            throw new IllegalArgumentException("Maximum amount must be greater than 0");
        }
        this.maxAmount = maxAmount;
    }

    public void setMinCreditScore(int minCreditScore) {
        if (minCreditScore < 300 || minCreditScore > 850) {
            throw new IllegalArgumentException("Credit score must be between 300 and 850");
        }
        this.minCreditScore = minCreditScore;
    }

    public boolean isEligible(User user) {
        return user.getSalary() >= minSalary && user.getCreditScore() >= minCreditScore;
    }

    public String eligibilityNote(User user) {
        List<String> reasons = new ArrayList<>();
        if (user.getSalary() < minSalary) {
            reasons.add("salary below " + Util.money(minSalary));
        }
        if (user.getCreditScore() < minCreditScore) {
            reasons.add("credit score below " + minCreditScore);
        }
        return reasons.isEmpty() ? "meets all requirements" : String.join(" and ", reasons);
    }

    // Match score out of 100: 40 for product type, 30 for salary, 30 for credit score
    public int calculateMatch(User user) {
        double typeScore = user.getNeed().equalsIgnoreCase(productName) ? 40 : 0;
        double salaryScore = minSalary <= 0 ? 30 : Math.min(1.0, user.getSalary() / minSalary) * 30;
        double creditScore = Math.min(1.0, (double) user.getCreditScore() / minCreditScore) * 30;
        return (int) Math.round(typeScore + salaryScore + creditScore);
    }

    public String shortLine() {
        return bankName + " - " + productName + " | " + String.format(Locale.US, "%.2f%%", interestRate)
                + " | min salary " + Util.money(minSalary) + " | max " + Util.money(maxAmount)
                + " | min credit " + minCreditScore;
    }

    public void showProduct(User user) {
        System.out.println(bankName + " - " + productName);
        System.out.println("  Interest Rate : " + String.format(Locale.US, "%.2f%%", interestRate));
        System.out.println("  Min Salary    : " + Util.money(minSalary));
        System.out.println("  Max Amount    : " + Util.money(maxAmount));
        System.out.println("  Min Credit    : " + minCreditScore);
        System.out.println("  Match Score   : " + calculateMatch(user) + "%");
        System.out.println("  Eligible      : " + (isEligible(user) ? "Yes" : "No - " + eligibilityNote(user)));
    }
}

// ---------- USER PROFILE ----------
class User {
    private String name;
    private double salary;
    private int creditScore;
    private String need;

    public User(String name, double salary, int creditScore, String need) {
        setName(name);
        setSalary(salary);
        setCreditScore(creditScore);
        setNeed(need);
    }

    public String getName() { return name; }
    public double getSalary() { return salary; }
    public int getCreditScore() { return creditScore; }
    public String getNeed() { return need; }

    public void setName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Name is required");
        }
        this.name = name.trim();
    }

    public void setSalary(double salary) {
        if (salary < 0) {
            throw new IllegalArgumentException("Salary cannot be negative");
        }
        this.salary = salary;
    }

    public void setCreditScore(int creditScore) {
        if (creditScore < 300 || creditScore > 850) {
            throw new IllegalArgumentException("Credit score must be between 300 and 850");
        }
        this.creditScore = creditScore;
    }

    public void setNeed(String need) {
        String type = BankProduct.normalizeType(need);
        if (type == null) {
            throw new IllegalArgumentException("Need must be Loan, Credit Card or Savings");
        }
        this.need = type;
    }

    public void showProfile() {
        System.out.println("\n--- YOUR PROFILE ---");
        System.out.println("Name         : " + name);
        System.out.println("Salary       : " + Util.money(salary));
        System.out.println("Credit Score : " + creditScore);
        System.out.println("Looking for  : " + need);
    }
}

// ---------- ACCOUNT (opened when an application is approved) ----------
class Account {
    private final String accountNumber;
    private final String holder;
    private final String bankName;
    private final String type;
    private double balance;
    private final double limit; // credit limit for Loan / Credit Card accounts, 0 for Savings
    private final List<String> history = new ArrayList<>();

    public Account(String accountNumber, String holder, String bankName, String type,
                   double openingBalance, double limit) {
        this.accountNumber = accountNumber;
        this.holder = holder;
        this.bankName = bankName;
        this.type = type;
        this.balance = Util.round2(openingBalance);
        this.limit = Util.round2(limit);
        addTransaction("Account opened with balance: " + Util.money(this.balance));
    }

    public String getAccountNumber() { return accountNumber; }
    public double getBalance() { return balance; }

    public String describe() {
        String text = accountNumber + " | " + bankName + " " + type + " | Balance: " + Util.money(balance);
        if (limit > 0) {
            text += " | Credit limit: " + Util.money(limit);
        }
        return text;
    }

    public boolean canWithdraw(double amount) {
        return amount <= Util.round2(balance + limit);
    }

    public boolean deposit(double amount) {
        if (amount <= 0) {
            System.out.println("Deposit must be greater than 0");
            return false;
        }
        amount = Util.round2(amount);
        credit(amount, "Deposited");
        System.out.println("Deposited " + Util.money(amount) + " | New Balance: " + Util.money(balance));
        return true;
    }

    public boolean withdraw(double amount) {
        if (amount <= 0) {
            System.out.println("Withdrawal must be greater than 0");
            return false;
        }
        amount = Util.round2(amount);
        if (!canWithdraw(amount)) {
            System.out.println(limit > 0
                    ? "Exceeds your credit limit of " + Util.money(limit) + "!"
                    : "Insufficient funds!");
            return false;
        }
        debit(amount, "Withdrew");
        System.out.println("Withdrew " + Util.money(amount) + " | New Balance: " + Util.money(balance));
        return true;
    }

    void credit(double amount, String description) {
        balance = Util.round2(balance + amount);
        addTransaction(description + ": " + Util.money(amount) + " | New Balance: " + Util.money(balance));
    }

    void debit(double amount, String description) {
        balance = Util.round2(balance - amount);
        addTransaction(description + ": " + Util.money(amount) + " | New Balance: " + Util.money(balance));
    }

    private void addTransaction(String text) {
        history.add("[" + Util.now() + "] " + text);
    }

    public String buildStatement() {
        String line = "==================================================";
        StringBuilder sb = new StringBuilder();
        sb.append(line).append("\n");
        sb.append("               ACCOUNT STATEMENT\n");
        sb.append(line).append("\n");
        sb.append("Account Number : ").append(accountNumber).append("\n");
        sb.append("Account Holder : ").append(holder).append("\n");
        sb.append("Bank / Product : ").append(bankName).append(" ").append(type).append("\n");
        if (limit > 0) {
            sb.append("Credit Limit   : ").append(Util.money(limit)).append("\n");
        }
        sb.append("Printed        : ").append(Util.now()).append("\n");
        sb.append("--------------------------------------------------\n");
        for (String t : history) {
            sb.append(t).append("\n");
        }
        sb.append("--------------------------------------------------\n");
        sb.append("Closing Balance: ").append(Util.money(balance)).append("\n");
        sb.append(line).append("\n");
        return sb.toString();
    }

    public void printStatement() {
        System.out.println();
        System.out.print(buildStatement());
    }

    // Writes the statement to a text file so it can be printed
    public void saveStatement() {
        String fileName = "statement_" + accountNumber + ".txt";
        try (PrintWriter out = new PrintWriter(fileName)) {
            out.print(buildStatement());
            System.out.println("Statement saved to " + fileName);
        } catch (IOException e) {
            System.out.println("Could not save statement: " + e.getMessage());
        }
    }
}

// ---------- APPLICATION ----------
class Application {
    static final String APPROVED = "APPROVED";
    static final String UNDER_REVIEW = "UNDER REVIEW";
    static final String DECLINED = "DECLINED";

    private final BankProduct product;
    private double requestedAmount;
    private String status = UNDER_REVIEW;
    private int matchScore;
    private Account account;

    public Application(BankProduct product, double requestedAmount) {
        this.product = product;
        this.requestedAmount = requestedAmount;
    }

    public BankProduct getProduct() { return product; }
    public double getRequestedAmount() { return requestedAmount; }
    public String getStatus() { return status; }
    public Account getAccount() { return account; }

    public void setRequestedAmount(double requestedAmount) { this.requestedAmount = requestedAmount; }
    public void setStatus(String status) { this.status = status; }
    public void setMatchScore(int matchScore) { this.matchScore = matchScore; }
    public void setAccount(Account account) { this.account = account; }

    public String describe() {
        String text = product.getBankName() + " - " + product.getProductName()
                + " | Amount: " + Util.money(requestedAmount)
                + " | Match: " + matchScore + "%"
                + " | Status: " + status;
        if (account != null) {
            text += " | Account: " + account.getAccountNumber();
        }
        return text;
    }
}

// ---------- MAIN - ONLY PUBLIC CLASS ----------
public class BankMatch {
    private static final Scanner sc = new Scanner(System.in);
    private static final List<BankProduct> products = new ArrayList<>();
    private static final List<BankProduct> saved = new ArrayList<>();
    private static final List<Application> applications = new ArrayList<>();
    private static final List<Account> accounts = new ArrayList<>();
    private static User user;
    private static int nextAccountNo = 1001;

    public static void main(String[] args) {
        // Banks posting products - like Companies posting Jobs
        products.add(new BankProduct("Capitec", "Loan", 12.5, 2500, 5000, 600));
        products.add(new BankProduct("FNB", "Loan", 15.0, 3200, 8000, 650));
        products.add(new BankProduct("ABSA", "Credit Card", 18.0, 800, 6000, 620));
        products.add(new BankProduct("Standard Bank", "Credit Card", 16.5, 1000, 10000, 680));
        products.add(new BankProduct("Nedbank", "Savings", 7.5, 0, 1000, 300));
        products.add(new BankProduct("Capitec", "Savings", 8.0, 0, 500, 300));

        System.out.println("=== Welcome to BankMatch ===");
        System.out.println("Find the bank product that matches YOU");

        try {
            createProfile();
            menuLoop();
        } catch (NoSuchElementException e) {
            System.out.println("\nInput ended. Goodbye!");
        }
        sc.close();
    }

    // ---------- INPUT HELPERS (no crashes on bad input) ----------
    private static String readLine(String prompt) {
        System.out.print(prompt);
        return sc.nextLine().trim();
    }

    private static String readNonEmpty(String prompt) {
        while (true) {
            String s = readLine(prompt);
            if (!s.isEmpty()) return s;
            System.out.println("This cannot be empty.");
        }
    }

    private static int readInt(String prompt, int min, int max) {
        while (true) {
            String s = readLine(prompt);
            try {
                int value = Integer.parseInt(s);
                if (value >= min && value <= max) return value;
            } catch (NumberFormatException ignored) {
                // fall through to the message below
            }
            System.out.println("Please enter a whole number from " + min + " to " + max + ".");
        }
    }

    private static double readDouble(String prompt, double min, double max) {
        while (true) {
            String s = readLine(prompt).replace("R", "").replace("r", "").replace(" ", "");
            try {
                double value = Double.parseDouble(s);
                if (!Double.isNaN(value) && !Double.isInfinite(value) && value >= min && value <= max) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
                // fall through to the message below
            }
            System.out.println("Please enter a number from " + Util.money(min) + " to " + Util.money(max) + ".");
        }
    }

    private static String readType(String prompt) {
        while (true) {
            String type = BankProduct.normalizeType(readLine(prompt));
            if (type != null) return type;
            System.out.println("Please type Loan, Credit Card or Savings.");
        }
    }

    private static boolean confirm(String prompt) {
        while (true) {
            String s = readLine(prompt + " (y/n): ").toLowerCase();
            if (s.equals("y") || s.equals("yes")) return true;
            if (s.equals("n") || s.equals("no")) return false;
        }
    }

    // ---------- 1. CREATE PROFILE ----------
    private static void createProfile() {
        System.out.println();
        user = readProfile();
        user.showProfile();
    }

    private static User readProfile() {
        String name = readNonEmpty("Enter your name: ");
        double salary = readDouble("Enter monthly salary (R): ", 0, 100000000);
        int credit = readInt("Enter credit score (300-850): ", 300, 850);
        String need = readType("What do you need? (Loan / Credit Card / Savings): ");
        return new User(name, salary, credit, need);
    }

    // ---------- 2. MENU - Like Job App ----------
    private static void menuLoop() {
        while (true) {
            System.out.println("\n--- MENU ---");
            System.out.println("1. Browse All Products with Match Score");
            System.out.println("2. Search / Filter by Product Type");
            System.out.println("3. Save / Bookmark a Product");
            System.out.println("4. Apply for a Product");
            System.out.println("5. View My Saved");
            System.out.println("6. View My Applications");
            System.out.println("7. Manage Saved (Replace / Remove)");
            System.out.println("8. Manage Applications (Update / Replace / Withdraw)");
            System.out.println("9. My Profile (View / Update / Replace)");
            System.out.println("10. Bank Products (Create / Replace / Update / Delete)");
            System.out.println("11. My Accounts (Deposit / Withdraw / Transfer / Statement)");
            System.out.println("0. Exit");
            int choice = readInt("Choose: ", 0, 11);

            try {
                switch (choice) {
                    case 1: browseAll(); break;
                    case 2: filterProducts(); break;
                    case 3: saveProduct(); break;
                    case 4: applyForProduct(); break;
                    case 5: viewSaved(); break;
                    case 6: viewApplications(); break;
                    case 7: manageSaved(); break;
                    case 8: manageApplications(); break;
                    case 9: manageProfile(); break;
                    case 10: manageProducts(); break;
                    case 11: manageAccounts(); break;
                    default:
                        System.out.println("Thanks for using BankMatch, " + user.getName() + "!");
                        return;
                }
            } catch (IllegalArgumentException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    // ---------- BROWSE / FILTER ----------
    private static void browseAll() {
        System.out.println("\n=== ALL PRODUCTS ===");
        if (products.isEmpty()) {
            System.out.println("No products available");
            return;
        }
        for (int i = 0; i < products.size(); i++) {
            System.out.println("\n[" + (i + 1) + "]");
            products.get(i).showProduct(user);
        }
    }

    private static void filterProducts() {
        String filter = readType("Filter by (Loan / Credit Card / Savings): ");
        System.out.println("\n=== FILTERED RESULTS ===");
        int count = 0;
        for (int i = 0; i < products.size(); i++) {
            BankProduct p = products.get(i);
            if (p.getProductName().equalsIgnoreCase(filter)) {
                System.out.println("\n[" + (i + 1) + "]");
                p.showProduct(user);
                count++;
            }
        }
        if (count == 0) System.out.println("No " + filter + " products found");
    }

    private static int pickProduct(String action) {
        if (products.isEmpty()) {
            System.out.println("No products available");
            return -1;
        }
        return readInt("Enter product number to " + action + " (1-" + products.size() + "): ",
                1, products.size()) - 1;
    }

    private static void printProductList() {
        for (int i = 0; i < products.size(); i++) {
            System.out.println("[" + (i + 1) + "] " + products.get(i).shortLine());
        }
    }

    // ---------- SAVE (bookmark) ----------
    private static void saveProduct() {
        int idx = pickProduct("SAVE");
        if (idx < 0) return;
        BankProduct p = products.get(idx);
        if (saved.contains(p)) {
            System.out.println("Already saved: " + p.getBankName() + " " + p.getProductName());
            return;
        }
        saved.add(p);
        System.out.println("Saved: " + p.getBankName() + " " + p.getProductName());
    }

    private static void viewSaved() {
        System.out.println("\n=== MY SAVED ===");
        for (BankProduct p : saved) p.showProduct(user);
        if (saved.isEmpty()) System.out.println("No saved products yet");
    }

    private static void printSavedList() {
        for (int i = 0; i < saved.size(); i++) {
            System.out.println("[" + (i + 1) + "] " + saved.get(i).getBankName() + " - " + saved.get(i).getProductName());
        }
    }

    private static void manageSaved() {
        while (true) {
            System.out.println("\n--- MANAGE SAVED ---");
            System.out.println("1. Replace a saved product with another");
            System.out.println("2. Remove a saved product");
            System.out.println("0. Back");
            int c = readInt("Choose: ", 0, 2);
            if (c == 0) return;
            if (saved.isEmpty()) {
                System.out.println("No saved products yet");
                continue;
            }
            printSavedList();
            int i = readInt("Enter saved number (1-" + saved.size() + "): ", 1, saved.size()) - 1;
            if (c == 1) {
                System.out.println("\nAvailable products:");
                printProductList();
                int newIdx = pickProduct("save instead");
                if (newIdx < 0) continue;
                BankProduct neu = products.get(newIdx);
                if (saved.contains(neu)) {
                    System.out.println("That product is already saved");
                    continue;
                }
                BankProduct old = saved.set(i, neu);
                System.out.println("Replaced " + old.getBankName() + " " + old.getProductName()
                        + " with " + neu.getBankName() + " " + neu.getProductName());
            } else {
                BankProduct removed = saved.remove(i);
                System.out.println("Removed: " + removed.getBankName() + " " + removed.getProductName());
            }
        }
    }

    // ---------- APPLY ----------
    private static boolean hasActiveApplication(BankProduct p) {
        for (Application a : applications) {
            if (a.getProduct() == p && !Application.DECLINED.equals(a.getStatus())) return true;
        }
        return false;
    }

    private static double askAmount(BankProduct p) {
        if (p.getProductName().equals("Savings")) {
            return readDouble("Opening deposit (R0 - " + Util.money(p.getMaxAmount()) + "): ", 0, p.getMaxAmount());
        }
        return readDouble("Amount requested (up to " + Util.money(p.getMaxAmount()) + "): ", 0.01, p.getMaxAmount());
    }

    private static void applyForProduct() {
        int idx = pickProduct("APPLY");
        if (idx < 0) return;
        BankProduct p = products.get(idx);
        if (hasActiveApplication(p)) {
            System.out.println("You already have an application for " + p.getBankName() + " " + p.getProductName());
            return;
        }
        double amount = askAmount(p);
        Application app = new Application(p, Util.round2(amount));
        evaluate(app);
        applications.add(app);
    }

    private static void evaluate(Application app) {
        BankProduct p = app.getProduct();
        int match = p.calculateMatch(user);
        app.setMatchScore(match);
        System.out.println("\nApplication Sent to " + p.getBankName() + "!");
        System.out.println("Your Match was: " + match + "%");
        if (!p.isEligible(user)) {
            app.setStatus(Application.DECLINED);
            System.out.println("Status: DECLINED - " + p.eligibilityNote(user));
        } else if (match >= 70) {
            app.setStatus(Application.APPROVED);
            Account acc = openAccount(app);
            app.setAccount(acc);
            System.out.println("Status: APPROVED - account " + acc.getAccountNumber() + " opened");
        } else {
            app.setStatus(Application.UNDER_REVIEW);
            System.out.println("Status: UNDER REVIEW - Bank will contact you");
        }
    }

    // Savings: the requested amount is the opening deposit.
    // Loan / Credit Card: the requested amount becomes the credit limit.
    private static Account openAccount(Application app) {
        BankProduct p = app.getProduct();
        boolean savings = p.getProductName().equals("Savings");
        double opening = savings ? app.getRequestedAmount() : 0;
        double limit = savings ? 0 : app.getRequestedAmount();
        Account acc = new Account("ACC" + nextAccountNo++, user.getName(),
                p.getBankName(), p.getProductName(), opening, limit);
        accounts.add(acc);
        return acc;
    }

    private static void viewApplications() {
        System.out.println("\n=== MY APPLICATIONS ===");
        printApplicationList();
        if (applications.isEmpty()) System.out.println("No applications yet");
    }

    private static void printApplicationList() {
        for (int i = 0; i < applications.size(); i++) {
            System.out.println("[" + (i + 1) + "] " + applications.get(i).describe());
        }
    }

    private static void manageApplications() {
        while (true) {
            System.out.println("\n--- MANAGE APPLICATIONS ---");
            System.out.println("1. Update the requested amount (only while under review)");
            System.out.println("2. Replace with a different product (only if no account yet)");
            System.out.println("3. Withdraw (delete) an application");
            System.out.println("0. Back");
            int c = readInt("Choose: ", 0, 3);
            if (c == 0) return;
            if (applications.isEmpty()) {
                System.out.println("No applications yet");
                continue;
            }
            printApplicationList();
            int i = readInt("Enter application number (1-" + applications.size() + "): ",
                    1, applications.size()) - 1;
            Application app = applications.get(i);

            if (c == 1) {
                if (!Application.UNDER_REVIEW.equals(app.getStatus())) {
                    System.out.println("Only applications that are UNDER REVIEW can be updated");
                    continue;
                }
                double amount = askAmount(app.getProduct());
                app.setRequestedAmount(Util.round2(amount));
                System.out.println("Updated: " + app.describe());
            } else if (c == 2) {
                if (app.getAccount() != null) {
                    System.out.println("This application already has an account, so it cannot be replaced");
                    continue;
                }
                System.out.println("\nAvailable products:");
                printProductList();
                int newIdx = pickProduct("apply for instead");
                if (newIdx < 0) continue;
                BankProduct neu = products.get(newIdx);
                if (neu == app.getProduct() || hasActiveApplication(neu)) {
                    System.out.println("You already have an application for that product");
                    continue;
                }
                double amount = askAmount(neu);
                Application replacement = new Application(neu, Util.round2(amount));
                evaluate(replacement);
                applications.set(i, replacement);
                System.out.println("Replaced the old application");
            } else {
                Account acc = app.getAccount();
                if (acc != null && acc.getBalance() != 0) {
                    System.out.println("Account " + acc.getAccountNumber() + " still has a balance of "
                            + Util.money(acc.getBalance()) + ". Clear it to R0.00 before withdrawing.");
                    continue;
                }
                if (!confirm("Withdraw this application" + (acc != null ? " and close account " + acc.getAccountNumber() : ""))) {
                    continue;
                }
                if (acc != null) accounts.remove(acc);
                applications.remove(i);
                System.out.println("Application withdrawn");
            }
        }
    }

    // ---------- PROFILE ----------
    private static void manageProfile() {
        while (true) {
            System.out.println("\n--- MY PROFILE ---");
            System.out.println("1. View profile");
            System.out.println("2. Update one detail");
            System.out.println("3. Replace the whole profile");
            System.out.println("0. Back");
            int c = readInt("Choose: ", 0, 3);
            if (c == 0) return;
            if (c == 1) {
                user.showProfile();
            } else if (c == 2) {
                System.out.println("1. Name  2. Salary  3. Credit score  4. What I need");
                int f = readInt("Which detail? ", 1, 4);
                if (f == 1) user.setName(readNonEmpty("New name: "));
                else if (f == 2) user.setSalary(readDouble("New monthly salary (R): ", 0, 100000000));
                else if (f == 3) user.setCreditScore(readInt("New credit score (300-850): ", 300, 850));
                else user.setNeed(readType("New need (Loan / Credit Card / Savings): "));
                user.showProfile();
            } else {
                user = readProfile();
                System.out.println("Profile replaced");
                user.showProfile();
            }
        }
    }

    // ---------- BANK PRODUCTS (banks posting products) ----------
    private static boolean usedByApplication(BankProduct p) {
        for (Application a : applications) {
            if (a.getProduct() == p) return true;
        }
        return false;
    }

    private static int indexOfProduct(String bank, String type) {
        for (int i = 0; i < products.size(); i++) {
            BankProduct p = products.get(i);
            if (p.getBankName().equalsIgnoreCase(bank.trim()) && p.getProductName().equalsIgnoreCase(type)) {
                return i;
            }
        }
        return -1;
    }

    private static BankProduct readProduct() {
        String bank = readNonEmpty("Bank name: ");
        String type = readType("Product type (Loan / Credit Card / Savings): ");
        double rate = readDouble("Interest rate (%): ", 0, 100);
        double minSalary = readDouble("Minimum monthly salary (R): ", 0, 100000000);
        double maxAmount = readDouble("Maximum amount (R): ", 0.01, 100000000);
        int minCredit = readInt("Minimum credit score (300-850): ", 300, 850);
        return new BankProduct(bank, type, rate, minSalary, maxAmount, minCredit);
    }

    private static void manageProducts() {
        while (true) {
            System.out.println("\n--- BANK PRODUCTS ---");
            System.out.println("1. Create (post a new product)");
            System.out.println("2. Replace a product");
            System.out.println("3. Update a product's terms");
            System.out.println("4. Delete a product");
            System.out.println("5. List products");
            System.out.println("0. Back");
            int c = readInt("Choose: ", 0, 5);
            if (c == 0) return;

            if (c == 1) {
                BankProduct p = readProduct();
                if (indexOfProduct(p.getBankName(), p.getProductName()) != -1) {
                    System.out.println(p.getBankName() + " already has a " + p.getProductName() + " product");
                    continue;
                }
                products.add(p);
                System.out.println("Posted: " + p.shortLine());
            } else if (c == 5) {
                printProductList();
            } else {
                if (products.isEmpty()) {
                    System.out.println("No products available");
                    continue;
                }
                printProductList();
                int idx = pickProduct(c == 2 ? "REPLACE" : c == 3 ? "UPDATE" : "DELETE");
                BankProduct old = products.get(idx);

                if (c == 2) {
                    if (usedByApplication(old)) {
                        System.out.println("Cannot replace: an application exists for this product");
                        continue;
                    }
                    BankProduct neu = readProduct();
                    int dup = indexOfProduct(neu.getBankName(), neu.getProductName());
                    if (dup != -1 && dup != idx) {
                        System.out.println(neu.getBankName() + " already has a " + neu.getProductName() + " product");
                        continue;
                    }
                    products.set(idx, neu);
                    for (int s = 0; s < saved.size(); s++) {
                        if (saved.get(s) == old) saved.set(s, neu);
                    }
                    System.out.println("Replaced with: " + neu.shortLine());
                } else if (c == 3) {
                    System.out.println("1. Interest rate  2. Minimum salary  3. Maximum amount  4. Minimum credit score");
                    int f = readInt("Which term? ", 1, 4);
                    if (f == 1) old.setInterestRate(readDouble("New interest rate (%): ", 0, 100));
                    else if (f == 2) old.setMinSalary(readDouble("New minimum salary (R): ", 0, 100000000));
                    else if (f == 3) old.setMaxAmount(readDouble("New maximum amount (R): ", 0.01, 100000000));
                    else old.setMinCreditScore(readInt("New minimum credit score (300-850): ", 300, 850));
                    System.out.println("Updated: " + old.shortLine());
                } else {
                    if (usedByApplication(old)) {
                        System.out.println("Cannot delete: an application exists for this product");
                        continue;
                    }
                    if (!confirm("Delete " + old.getBankName() + " " + old.getProductName())) continue;
                    products.remove(idx);
                    while (saved.remove(old)) {
                        // also drop it from the saved list
                    }
                    System.out.println("Product deleted");
                }
            }
        }
    }

    // ---------- MY ACCOUNTS: deposit, withdraw, transfer, statements ----------
    private static void printAccountList() {
        for (int i = 0; i < accounts.size(); i++) {
            System.out.println("[" + (i + 1) + "] " + accounts.get(i).describe());
        }
    }

    private static Account pickAccount(String prompt) {
        printAccountList();
        int i = readInt(prompt + " (1-" + accounts.size() + "): ", 1, accounts.size()) - 1;
        return accounts.get(i);
    }

    private static void manageAccounts() {
        while (true) {
            System.out.println("\n--- MY ACCOUNTS ---");
            System.out.println("1. List accounts");
            System.out.println("2. Deposit");
            System.out.println("3. Withdraw");
            System.out.println("4. Transfer between my accounts");
            System.out.println("5. Print statement");
            System.out.println("0. Back");
            int c = readInt("Choose: ", 0, 5);
            if (c == 0) return;
            if (accounts.isEmpty()) {
                System.out.println("No accounts yet. An approved application opens one.");
                continue;
            }
            if (c == 1) {
                printAccountList();
            } else if (c == 2) {
                Account a = pickAccount("Deposit into account");
                a.deposit(readDouble("Amount (R): ", 0.01, 100000000));
            } else if (c == 3) {
                Account a = pickAccount("Withdraw from account");
                a.withdraw(readDouble("Amount (R): ", 0.01, 100000000));
            } else if (c == 4) {
                transfer();
            } else {
                Account a = pickAccount("Print statement for account");
                a.printStatement();
                a.saveStatement();
            }
        }
    }

    private static void transfer() {
        if (accounts.size() < 2) {
            System.out.println("You need at least two accounts to transfer");
            return;
        }
        Account from = pickAccount("Transfer FROM account");
        Account to = pickAccount("Transfer TO account");
        if (from == to) {
            System.out.println("Cannot transfer to the same account");
            return;
        }
        double amount = Util.round2(readDouble("Amount (R): ", 0.01, 100000000));
        if (!from.canWithdraw(amount)) {
            System.out.println("Transfer failed: not enough available funds in " + from.getAccountNumber());
            return;
        }
        from.debit(amount, "Transfer out to " + to.getAccountNumber());
        to.credit(amount, "Transfer in from " + from.getAccountNumber());
        System.out.println("Transferred " + Util.money(amount) + " from " + from.getAccountNumber()
                + " to " + to.getAccountNumber());
    }
}