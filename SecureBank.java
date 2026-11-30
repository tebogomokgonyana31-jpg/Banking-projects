
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// ---------- BASE CLASS ----------
class BankAccount {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final String accountNumber;
    private String accountHolder;
    private double balance;
    private final List<String> transactionHistory = new ArrayList<>();

    public BankAccount(String accountNumber, String accountHolder, double initialBalance) {
        if (accountNumber == null || accountNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("Account number is required");
        }
        if (accountHolder == null || accountHolder.trim().isEmpty()) {
            throw new IllegalArgumentException("Account holder is required");
        }
        if (initialBalance < 0) {
            throw new IllegalArgumentException("Initial balance cannot be negative");
        }
        this.accountNumber = accountNumber.trim();
        this.accountHolder = accountHolder.trim();
        this.balance = round2(initialBalance);
        addTransaction("Account created with balance: " + money(this.balance));
    }

    // ---------- Helpers ----------
    static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    static String money(double value) {
        return String.format(Locale.US, "R%.2f", value);
    }

    // ---------- Getters / setters (encapsulation) ----------
    public String getAccountNumber() { return accountNumber; }
    public String getAccountHolder() { return accountHolder; }
    public double getBalance() { return balance; }
    public String getAccountType() { return "General Account"; }

    public void setAccountHolder(String newHolder) {
        if (newHolder == null || newHolder.trim().isEmpty()) {
            System.out.println("Account holder name cannot be empty");
            return;
        }
        String old = accountHolder;
        accountHolder = newHolder.trim();
        addTransaction("Account holder changed from " + old + " to " + accountHolder);
    }

    // ---------- Operations ----------
    public void checkBalance() {
        System.out.println("Account: " + accountNumber + " | Holder: " + accountHolder
                + " | Type: " + getAccountType() + " | Balance: " + money(balance));
    }

    public boolean deposit(double amount) {
        if (amount <= 0) {
            System.out.println("Deposit must be greater than 0");
            return false;
        }
        amount = round2(amount);
        credit(amount, "Deposited");
        System.out.println("Deposited " + money(amount));
        return true;
    }

    public boolean withdraw(double amount) {
        if (amount <= 0) {
            System.out.println("Withdrawal must be greater than 0");
            return false;
        }
        amount = round2(amount);
        if (!canWithdraw(amount)) {
            return false;
        }
        debit(amount, "Withdrew");
        System.out.println("Withdrew " + money(amount));
        return true;
    }

    // Each account type decides its own withdrawal rule (prints its own message when refusing)
    protected boolean canWithdraw(double amount) {
        if (amount > balance) {
            System.out.println("Insufficient funds!");
            return false;
        }
        return true;
    }

    // Low-level balance changes: used by deposit/withdraw/interest/transfer
    void credit(double amount, String description) {
        balance = round2(balance + amount);
        addTransaction(description + ": " + money(amount) + " | New Balance: " + money(balance));
    }

    void debit(double amount, String description) {
        balance = round2(balance - amount);
        addTransaction(description + ": " + money(amount) + " | New Balance: " + money(balance));
    }

    protected void addTransaction(String transaction) {
        transactionHistory.add("[" + LocalDateTime.now().format(TIME_FMT) + "] " + transaction);
    }

    // ---------- History and statements ----------
    public void showTransactionHistory() {
        System.out.println("\n--- Transaction History for " + accountNumber + " ---");
        for (String t : transactionHistory) {
            System.out.println(t);
        }
    }

    public String buildStatement() {
        StringBuilder sb = new StringBuilder();
        String line = "==================================================";
        sb.append(line).append("\n");
        sb.append("               ACCOUNT STATEMENT\n");
        sb.append(line).append("\n");
        sb.append("Account Number : ").append(accountNumber).append("\n");
        sb.append("Account Holder : ").append(accountHolder).append("\n");
        sb.append("Account Type   : ").append(getAccountType()).append("\n");
        sb.append("Printed        : ").append(LocalDateTime.now().format(TIME_FMT)).append("\n");
        sb.append("--------------------------------------------------\n");
        for (String t : transactionHistory) {
            sb.append(t).append("\n");
        }
        sb.append("--------------------------------------------------\n");
        sb.append("Closing Balance: ").append(money(balance)).append("\n");
        sb.append(line).append("\n");
        return sb.toString();
    }

    public void printStatement() {
        System.out.println();
        System.out.print(buildStatement());
    }

    // Writes the statement to a text file so it can be printed
    public boolean saveStatement() {
        String fileName = "statement_" + accountNumber + ".txt";
        try (PrintWriter out = new PrintWriter(fileName)) {
            out.print(buildStatement());
            System.out.println("Statement saved to " + fileName);
            return true;
        } catch (IOException e) {
            System.out.println("Could not save statement: " + e.getMessage());
            return false;
        }
    }
}

// ---------- INHERITANCE: SAVINGS ----------
class SavingsAccount extends BankAccount {
    private static final double MIN_BALANCE = 100;
    private double interestRate; // percent per period

    public SavingsAccount(String accountNumber, String accountHolder, double initialBalance, double interestRate) {
        super(accountNumber, accountHolder, initialBalance);
        if (interestRate < 0) {
            throw new IllegalArgumentException("Interest rate cannot be negative");
        }
        this.interestRate = interestRate;
    }

    public double getInterestRate() { return interestRate; }

    public void setInterestRate(double interestRate) {
        if (interestRate < 0) {
            System.out.println("Interest rate cannot be negative");
            return;
        }
        this.interestRate = interestRate;
        addTransaction("Interest rate changed to " + interestRate + "%");
    }

    @Override
    public String getAccountType() { return "Savings Account (" + interestRate + "% interest)"; }

    public void addInterest() {
        double interest = round2(getBalance() * interestRate / 100);
        if (interest <= 0) {
            System.out.println("No interest to add");
            return;
        }
        credit(interest, "Interest added");
        System.out.println("Interest added: " + money(interest));
    }

    @Override
    protected boolean canWithdraw(double amount) {
        if (getBalance() - amount < MIN_BALANCE) {
            System.out.println("Savings account must maintain minimum R100 balance!");
            return false;
        }
        return true;
    }
}

// ---------- INHERITANCE: CHECKING ----------
class CheckingAccount extends BankAccount {
    private double overdraftLimit;

    public CheckingAccount(String accountNumber, String accountHolder, double initialBalance, double overdraftLimit) {
        super(accountNumber, accountHolder, initialBalance);
        if (overdraftLimit < 0) {
            throw new IllegalArgumentException("Overdraft limit cannot be negative");
        }
        this.overdraftLimit = overdraftLimit;
    }

    public double getOverdraftLimit() { return overdraftLimit; }

    public void setOverdraftLimit(double overdraftLimit) {
        if (overdraftLimit < 0) {
            System.out.println("Overdraft limit cannot be negative");
            return;
        }
        if (getBalance() < -overdraftLimit) {
            System.out.println("New limit is lower than the amount currently overdrawn");
            return;
        }
        this.overdraftLimit = overdraftLimit;
        addTransaction("Overdraft limit changed to " + money(overdraftLimit));
    }

    @Override
    public String getAccountType() { return "Checking Account (overdraft " + money(overdraftLimit) + ")"; }

    @Override
    protected boolean canWithdraw(double amount) {
        if (amount > getBalance() + overdraftLimit) {
            System.out.println("Exceeds overdraft limit!");
            return false;
        }
        return true;
    }
}

// ---------- BANK: CREATE / REPLACE / UPDATE / DELETE + TRANSFER ----------
class Bank {
    private final Map<String, BankAccount> accounts = new LinkedHashMap<>();

    // CREATE
    public boolean createAccount(BankAccount account) {
        if (accounts.containsKey(account.getAccountNumber())) {
            System.out.println("Account " + account.getAccountNumber() + " already exists");
            return false;
        }
        accounts.put(account.getAccountNumber(), account);
        System.out.println("Created account " + account.getAccountNumber());
        return true;
    }

    // READ
    public BankAccount find(String accountNumber) {
        BankAccount a = accounts.get(accountNumber);
        if (a == null) {
            System.out.println("Account " + accountNumber + " not found");
        }
        return a;
    }

    public void listAccounts() {
        System.out.println("\n--- All Accounts ---");
        if (accounts.isEmpty()) {
            System.out.println("(no accounts)");
        }
        for (BankAccount a : accounts.values()) {
            a.checkBalance();
        }
    }

    // REPLACE: swaps the whole account for a new one with the same account number
    public boolean replaceAccount(String accountNumber, BankAccount replacement) {
        if (!accounts.containsKey(accountNumber)) {
            System.out.println("Account " + accountNumber + " not found");
            return false;
        }
        if (!replacement.getAccountNumber().equals(accountNumber)) {
            System.out.println("Replacement must keep the same account number");
            return false;
        }
        accounts.put(accountNumber, replacement);
        System.out.println("Replaced account " + accountNumber);
        return true;
    }

    // UPDATE
    public boolean updateHolder(String accountNumber, String newHolder) {
        BankAccount a = find(accountNumber);
        if (a == null) return false;
        a.setAccountHolder(newHolder);
        return true;
    }

    public boolean updateInterestRate(String accountNumber, double newRate) {
        BankAccount a = find(accountNumber);
        if (a == null) return false;
        if (!(a instanceof SavingsAccount)) {
            System.out.println("Account " + accountNumber + " is not a savings account");
            return false;
        }
        ((SavingsAccount) a).setInterestRate(newRate);
        return true;
    }

    public boolean updateOverdraftLimit(String accountNumber, double newLimit) {
        BankAccount a = find(accountNumber);
        if (a == null) return false;
        if (!(a instanceof CheckingAccount)) {
            System.out.println("Account " + accountNumber + " is not a checking account");
            return false;
        }
        ((CheckingAccount) a).setOverdraftLimit(newLimit);
        return true;
    }

    // DELETE: only accounts with a zero balance can be closed
    public boolean deleteAccount(String accountNumber) {
        BankAccount a = find(accountNumber);
        if (a == null) return false;
        if (a.getBalance() != 0) {
            System.out.println("Cannot close account " + accountNumber + ": balance is "
                    + BankAccount.money(a.getBalance()) + " (must be R0.00)");
            return false;
        }
        accounts.remove(accountNumber);
        System.out.println("Deleted account " + accountNumber);
        return true;
    }

    // TRANSFER
    public boolean transfer(String fromNumber, String toNumber, double amount) {
        if (fromNumber.equals(toNumber)) {
            System.out.println("Cannot transfer to the same account");
            return false;
        }
        if (amount <= 0) {
            System.out.println("Transfer must be greater than 0");
            return false;
        }
        BankAccount from = find(fromNumber);
        BankAccount to = find(toNumber);
        if (from == null || to == null) return false;

        amount = BankAccount.round2(amount);
        if (!from.canWithdraw(amount)) {
            System.out.println("Transfer failed");
            return false;
        }
        from.debit(amount, "Transfer out to " + toNumber);
        to.credit(amount, "Transfer in from " + fromNumber);
        System.out.println("Transferred " + BankAccount.money(amount) + " from " + fromNumber + " to " + toNumber);
        return true;
    }
}

// ---------- MAIN - ONLY PUBLIC CLASS ----------
public class SecureBank {
    public static void main(String[] args) {
        Bank bank = new Bank();

        // CREATE
        SavingsAccount savings = new SavingsAccount("1001", "Tebogo Gift", 1000, 5);
        CheckingAccount checking = new CheckingAccount("2001", "Tebogo Gift", 500, 1000);
        bank.createAccount(savings);
        bank.createAccount(checking);

        // Savings: balance check, deposit, withdraw, interest, history
        savings.checkBalance();
        savings.deposit(500);
        savings.withdraw(200);
        savings.addInterest();
        savings.showTransactionHistory();

        System.out.println("\n----------------\n");

        // Checking: withdraw with overdraft
        checking.checkBalance();
        checking.withdraw(1200);
        checking.deposit(300);
        checking.showTransactionHistory();

        System.out.println("\n----------------\n");

        // TRANSFER
        bank.transfer("1001", "2001", 300);
        bank.transfer("2001", "1001", 99999); // should fail (over limit)

        // UPDATE
        bank.updateHolder("1001", "Tebogo Gift Mokgonyana");
        bank.updateInterestRate("1001", 6);
        bank.updateOverdraftLimit("2001", 2000);

        // REPLACE (same account number, new account object)
        bank.replaceAccount("2001", new CheckingAccount("2001", "Tebogo Gift Mokgonyana", 800, 1500));

        // DELETE
        bank.createAccount(new SavingsAccount("3001", "Temp Account", 0, 3));
        bank.deleteAccount("3001"); // works: balance is 0
        bank.deleteAccount("1001"); // refused: balance is not 0

        bank.listAccounts();

        // PRINTABLE STATEMENTS
        savings.printStatement();
        savings.saveStatement();
        bank.find("2001").saveStatement();
    }
}