import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;

/**
 * BankStatement - console banking app with PDF statement output.
 * Java port of the Python "facture_pdf.py" invoice generator, adapted to banking:
 *   CREATE / READ / REPLACE / UPDATE / DELETE accounts,
 *   deposits, withdrawals, transfers, and printable PDF statements.
 * No external libraries: the PDF is written by the small Pdf class below.
 */
public class BankStatement {

    // Same blue as the Python script (#17365D)
    static final double[] BLUE = {0x17 / 255.0, 0x36 / 255.0, 0x5D / 255.0};
    static final double[] WHITE = {1, 1, 1};
    static final double[] BLACK = {0, 0, 0};
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    // ---------------------------------------------------------------- model
    static class Tx {
        final LocalDateTime when = LocalDateTime.now();
        final String type;
        final String description;
        final double amount;        // signed: + credit, - debit
        final double balanceAfter;

        Tx(String type, String description, double amount, double balanceAfter) {
            this.type = type;
            this.description = description;
            this.amount = amount;
            this.balanceAfter = balanceAfter;
        }
    }

    static class Account {
        final String id;
        String holder;
        double balance;
        final List<Tx> history = new ArrayList<>();

        Account(String id, String holder) {
            this.id = id;
            this.holder = holder;
        }
    }

    // ----------------------------------------------------------------- bank
    static final Map<String, Account> accounts = new LinkedHashMap<>();
    static int nextId = 1001;

    // CREATE
    static Account createAccount(String holder, double opening) {
        Account a = new Account("ACC-" + nextId++, holder);
        accounts.put(a.id, a);
        if (opening > 0) {
            a.balance = opening;
            a.history.add(new Tx("DEPOSIT", "Opening deposit", opening, a.balance));
        }
        return a;
    }

    // REPLACE - overwrite the whole record (new holder, new opening balance, history cleared)
    static void replaceAccount(Account a, String holder, double opening) {
        a.holder = holder;
        a.history.clear();
        a.balance = 0;
        if (opening > 0) {
            a.balance = opening;
            a.history.add(new Tx("DEPOSIT", "Opening deposit (replaced)", opening, a.balance));
        }
    }

    // UPDATE - change only the holder name
    static void updateHolder(Account a, String holder) {
        a.holder = holder;
    }

    // DELETE
    static boolean deleteAccount(String id) {
        return accounts.remove(id) != null;
    }

    static void deposit(Account a, double amount) {
        a.balance += amount;
        a.history.add(new Tx("DEPOSIT", "Cash deposit", amount, a.balance));
    }

    static boolean withdraw(Account a, double amount) {
        if (amount > a.balance) return false;
        a.balance -= amount;
        a.history.add(new Tx("WITHDRAWAL", "Cash withdrawal", -amount, a.balance));
        return true;
    }

    static boolean transfer(Account from, Account to, double amount) {
        if (from == to || amount > from.balance) return false;
        from.balance -= amount;
        to.balance += amount;
        from.history.add(new Tx("TRANSFER OUT", "To " + to.id, -amount, from.balance));
        to.history.add(new Tx("TRANSFER IN", "From " + from.id, amount, to.balance));
        return true;
    }

    // ------------------------------------------------------- PDF statement
    static String money(double v) {
        return String.format(Locale.US, "R %,.2f", v);
    }

    static String printStatement(Account a) throws IOException {
        final double W = 595, H = 842;
        Pdf pdf = new Pdf();
        pdf.newPage();

        // Header band
        pdf.rect(0, H - 110, W, 110, BLUE);
        pdf.text(50, H - 65, true, 24, WHITE, "GLOBAL BANK");
        pdf.text(50, H - 88, false, 12, WHITE, "ACCOUNT STATEMENT");

        // Client block
        pdf.text(50, H - 145, false, 12, BLACK, "Client : " + a.holder + "  (" + a.id + ")");
        pdf.text(50, H - 165, false, 12, BLACK,
                "Date : " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));

        double y = H - 220;
        tableHeader(pdf, y, W);
        y -= 35;

        double in = 0, out = 0;
        for (Tx t : a.history) {
            if (t.amount > 0) in += t.amount; else out += -t.amount;
            row(pdf, y, t);
            y -= 25;
            if (y < 100) {
                pdf.newPage();
                y = H - 70;
                tableHeader(pdf, y, W);
                y -= 35;
            }
        }

        if (y < 130) {
            pdf.newPage();
            y = H - 70;
        }
        pdf.line(350, y, 535, y);
        pdf.rightText(535, y - 20, false, 10, BLACK, "Total deposits : " + money(in));
        pdf.rightText(535, y - 36, false, 10, BLACK, "Total withdrawals : " + money(out));
        pdf.rightText(535, y - 56, true, 13, BLACK, "CLOSING BALANCE : " + money(a.balance));

        String name = "statement_" + a.id + "_"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".pdf";
        Files.write(Paths.get(name), pdf.build());
        return name;
    }

    static void tableHeader(Pdf pdf, double y, double w) {
        pdf.rect(45, y - 8, w - 90, 28, BLUE);
        pdf.text(55, y, true, 10, WHITE, "Date");
        pdf.text(135, y, true, 10, WHITE, "Description");
        pdf.text(300, y, true, 10, WHITE, "Type");
        pdf.rightText(455, y, true, 10, WHITE, "Amount");
        pdf.rightText(535, y, true, 10, WHITE, "Balance");
    }

    static void row(Pdf pdf, double y, Tx t) {
        String desc = t.description.length() > 22 ? t.description.substring(0, 22) : t.description;
        pdf.text(55, y, false, 10, BLACK, t.when.format(DATE).substring(0, 10));
        pdf.text(135, y, false, 10, BLACK, desc);
        pdf.text(300, y, false, 10, BLACK, t.type);
        pdf.rightText(455, y, false, 10, BLACK, money(t.amount));
        pdf.rightText(535, y, false, 10, BLACK, money(t.balanceAfter));
    }

    // ------------------------------------------------- minimal PDF writer
    static class Pdf {
        private final List<StringBuilder> pages = new ArrayList<>();
        private StringBuilder cur;

        void newPage() {
            cur = new StringBuilder();
            pages.add(cur);
        }

        private static String f(double v) {
            return String.format(Locale.US, "%.2f", v);
        }

        private static String esc(String s) {
            StringBuilder b = new StringBuilder();
            for (char c : s.toCharArray()) {
                if (c == '(' || c == ')' || c == '\\') b.append('\\').append(c);
                else if (c < 32 || c > 126) b.append('?');
                else b.append(c);
            }
            return b.toString();
        }

        private static String textOp(double x, double y, boolean bold, int size, double[] c, String s) {
            return f(c[0]) + " " + f(c[1]) + " " + f(c[2]) + " rg BT /" + (bold ? "F2" : "F1") + " "
                    + size + " Tf " + f(x) + " " + f(y) + " Td (" + esc(s) + ") Tj ET\n";
        }

        void rect(double x, double y, double w, double h, double[] c) {
            cur.append(f(c[0])).append(' ').append(f(c[1])).append(' ').append(f(c[2])).append(" rg ")
               .append(f(x)).append(' ').append(f(y)).append(' ').append(f(w)).append(' ').append(f(h))
               .append(" re f\n");
        }

        void text(double x, double y, boolean bold, int size, double[] c, String s) {
            cur.append(textOp(x, y, bold, size, c, s));
        }

        // Approximate Helvetica width (0.55 em per character) for right alignment
        void rightText(double xRight, double y, boolean bold, int size, double[] c, String s) {
            double w = s.length() * size * (bold ? 0.58 : 0.55);
            text(xRight - w, y, bold, size, c, s);
        }

        void line(double x1, double y1, double x2, double y2) {
            cur.append("0 0 0 RG 0.8 w ").append(f(x1)).append(' ').append(f(y1)).append(" m ")
               .append(f(x2)).append(' ').append(f(y2)).append(" l S\n");
        }

        void line(double x1, double y, double x2) {
            line(x1, y, x2, y);
        }

        byte[] build() throws IOException {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            List<Integer> off = new ArrayList<>();
            put(o, "%PDF-1.4\n");
            int n = pages.size();

            StringBuilder kids = new StringBuilder();
            for (int i = 0; i < n; i++) kids.append(5 + 2 * i).append(" 0 R ");

            obj(o, off, "<< /Type /Catalog /Pages 2 0 R >>");
            obj(o, off, "<< /Type /Pages /Kids [" + kids + "] /Count " + n + " >>");
            obj(o, off, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");
            obj(o, off, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>");

            for (int i = 0; i < n; i++) {
                String content = pages.get(i)
                        + textOp(280, 30, false, 9, new double[]{0.4, 0.4, 0.4}, "Page " + (i + 1) + " / " + n);
                int len = content.getBytes(StandardCharsets.ISO_8859_1).length;
                obj(o, off, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                        + "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents " + (6 + 2 * i) + " 0 R >>");
                obj(o, off, "<< /Length " + len + " >>\nstream\n" + content + "endstream");
            }

            int xref = o.size();
            put(o, "xref\n0 " + (off.size() + 1) + "\n0000000000 65535 f \n");
            for (int p : off) put(o, String.format("%010d 00000 n \n", p));
            put(o, "trailer\n<< /Size " + (off.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
            return o.toByteArray();
        }

        private static void obj(ByteArrayOutputStream o, List<Integer> off, String body) throws IOException {
            off.add(o.size());
            put(o, off.size() + " 0 obj\n" + body + "\nendobj\n");
        }

        private static void put(ByteArrayOutputStream o, String s) throws IOException {
            o.write(s.getBytes(StandardCharsets.ISO_8859_1));
        }
    }

    // ----------------------------------------------------------- console UI
    static final Scanner in = new Scanner(System.in);

    static String askText(String label) {
        while (true) {
            System.out.print(label);
            String s = in.nextLine().trim();
            if (!s.isEmpty()) return s;
            System.out.println("Value required.");
        }
    }

    static double askAmount(String label, boolean allowZero) {
        while (true) {
            System.out.print(label);
            try {
                double v = Double.parseDouble(in.nextLine().trim().replace(',', '.'));
                if (v > 0 || (allowZero && v == 0)) return v;
            } catch (NumberFormatException ignored) { }
            System.out.println("Invalid amount.");
        }
    }

    static Account askAccount(String label) {
        System.out.print(label);
        String id = in.nextLine().trim().toUpperCase();
        Account a = accounts.get(id);
        if (a == null) System.out.println("Account not found.");
        return a;
    }

    static void listAccounts() {
        if (accounts.isEmpty()) {
            System.out.println("No accounts yet.");
            return;
        }
        System.out.printf("%-10s %-25s %15s%n", "ID", "Holder", "Balance");
        for (Account a : accounts.values())
            System.out.printf("%-10s %-25s %15s%n", a.id, a.holder, money(a.balance));
    }

    public static void main(String[] args) {
        while (true) {
            System.out.println("\n=== GLOBAL BANK ===");
            System.out.println("1 Create account      2 View accounts      3 Replace account");
            System.out.println("4 Update holder       5 Delete account     6 Deposit");
            System.out.println("7 Withdraw            8 Transfer           9 Print statement (PDF)");
            System.out.println("0 Exit");
            System.out.print("Choice : ");
            String c = in.hasNextLine() ? in.nextLine().trim() : "0";
            try {
                switch (c) {
                    case "1": {
                        String h = askText("Holder name : ");
                        double o = askAmount("Opening deposit (0 for none) : ", true);
                        System.out.println("Created " + createAccount(h, o).id);
                        break;
                    }
                    case "2":
                        listAccounts();
                        break;
                    case "3": {
                        Account a = askAccount("Account ID to replace : ");
                        if (a != null) {
                            replaceAccount(a, askText("New holder name : "),
                                    askAmount("New opening balance : ", true));
                            System.out.println("Account replaced.");
                        }
                        break;
                    }
                    case "4": {
                        Account a = askAccount("Account ID : ");
                        if (a != null) {
                            updateHolder(a, askText("New holder name : "));
                            System.out.println("Holder updated.");
                        }
                        break;
                    }
                    case "5": {
                        Account a = askAccount("Account ID to delete : ");
                        if (a != null) {
                            System.out.print("Type YES to confirm : ");
                            if (in.nextLine().trim().equalsIgnoreCase("YES"))
                                System.out.println(deleteAccount(a.id) ? "Account deleted." : "Failed.");
                            else System.out.println("Cancelled.");
                        }
                        break;
                    }
                    case "6": {
                        Account a = askAccount("Account ID : ");
                        if (a != null) {
                            deposit(a, askAmount("Amount : ", false));
                            System.out.println("New balance : " + money(a.balance));
                        }
                        break;
                    }
                    case "7": {
                        Account a = askAccount("Account ID : ");
                        if (a != null) {
                            System.out.println(withdraw(a, askAmount("Amount : ", false))
                                    ? "New balance : " + money(a.balance) : "Insufficient funds.");
                        }
                        break;
                    }
                    case "8": {
                        Account from = askAccount("From account : ");
                        Account to = from == null ? null : askAccount("To account : ");
                        if (from != null && to != null) {
                            System.out.println(transfer(from, to, askAmount("Amount : ", false))
                                    ? "Transfer done." : "Transfer failed (same account or insufficient funds).");
                        }
                        break;
                    }
                    case "9": {
                        Account a = askAccount("Account ID : ");
                        if (a != null) System.out.println("Statement generated : " + printStatement(a));
                        break;
                    }
                    case "0":
                        System.out.println("Goodbye.");
                        return;
                    default:
                        System.out.println("Invalid choice.");
                }
            } catch (IOException e) {
                System.out.println("Could not write PDF : " + e.getMessage());
            }
        }
    }
}