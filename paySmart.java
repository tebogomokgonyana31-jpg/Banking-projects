import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class paySmart {
    static final String SAVE_FILE = "my_loans.txt";
    static final String BANKS_FILE = "banks.txt";

    static JTextField loanField, depositField, rateField, yearsField,
            salaryField, debtField, balloonField, extraField;
    static JComboBox<Object> bankCombo;
    static JLabel resultLabel;
    static DefaultTableModel scheduleModel;
    static DefaultTableModel compareModel;
    static DefaultTableModel banksModel;
    static boolean refreshingBankCombo = false;

    /** A bank and its yearly interest rate (%). Works for any bank you add. */
    static class Bank {
        final String name;
        final double rate;

        Bank(String name, double rate) {
            this.name = name;
            this.rate = rate;
        }

        @Override
        public String toString() {
            return name + " (" + rate + "%)";
        }
    }

    /** One row of the bank comparison. */
    static class Quote {
        String name; 
        double rate, monthly, interest, total;
        Quote(String name, double rate, double monthly, double interest, double total) {
            this.name = name; this.rate = rate; this.monthly = monthly;
            this.interest = interest; this.total = total;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> buildUi());
    }

    static void buildUi() {
        JFrame window = new JFrame("paySmart - Bank Loan Calculator");
        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        window.setLayout(new BorderLayout(8, 8));

        JLabel title = new JLabel("paySmart", SwingConstants.CENTER);
        title.setFont(new Font("Arial", Font.BOLD, 20));
        title.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        window.add(title, BorderLayout.NORTH);

        banksModel = new DefaultTableModel(new String[]{"Bank", "Rate % per year"}, 0);
        loadBanks();

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Loan", buildLoanTab());
        tabs.addTab("Compare Banks", buildCompareTab());
        tabs.addTab("Manage Banks", buildBanksTab());
        window.add(tabs, BorderLayout.CENTER);

        // Save / history buttons
        JButton saveBtn = new JButton("Save This Loan");
        JButton historyBtn = new JButton("Show Saved Loans");
        JPanel bottom = new JPanel(new GridLayout(1, 2, 10, 0));
        bottom.setBorder(BorderFactory.createEmptyBorder(0, 15, 10, 15));
        bottom.add(saveBtn);
        bottom.add(historyBtn);
        window.add(bottom, BorderLayout.SOUTH);
        saveBtn.addActionListener(e -> saveLoan(window));
        historyBtn.addActionListener(e -> showHistory(window));

        // Any change to the bank list is saved and refreshes the dropdown
        banksModel.addTableModelListener(e -> { saveBanks(); refreshCombo(); });
        refreshCombo();

        window.setSize(700, 880);
        window.setMinimumSize(new Dimension(620, 720));
        window.setLocationRelativeTo(null);
        window.setVisible(true);
    }

    // ------------------------------------------------------------ LOAN TAB
    static JPanel buildLoanTab() {
        JPanel form = new JPanel(new GridLayout(0, 2, 10, 6));

        bankCombo = new JComboBox<>();
        form.add(new JLabel("Bank (fills the rate for you):"));
        form.add(bankCombo);
        bankCombo.addActionListener(e -> {
            if (refreshingBankCombo) return;
            Object sel = bankCombo.getSelectedItem();
            if (sel instanceof Bank) rateField.setText(String.valueOf(((Bank) sel).rate));
        });

        loanField = addInput(form, "Car Price / Loan Amount (R):", "250000");
        depositField = addInput(form, "Deposit (R):", "50000");
        rateField = addInput(form, "Interest Rate % per year:", "11.5");
        yearsField = addInput(form, "Years:", "5");
        balloonField = addInput(form, "Balloon Payment at end (R):", "0");
        extraField = addInput(form, "Extra Payment per month (R):", "500");
        salaryField = addInput(form, "Monthly Salary (R):", "15000");
        debtField = addInput(form, "Other Monthly Debt (R):", "2000");

        JButton calcBtn = new JButton("CALCULATE + COMPARE BANKS + AMORTIZATION");
        calcBtn.setBackground(new Color(0, 130, 0));
        calcBtn.setForeground(Color.WHITE);
        calcBtn.setFont(new Font("Arial", Font.BOLD, 13));
        calcBtn.addActionListener(e -> calculate());

        resultLabel = new JLabel("<html>Result will show here</html>");
        resultLabel.setBorder(BorderFactory.createEmptyBorder(6, 2, 6, 2));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setBorder(BorderFactory.createEmptyBorder(8, 15, 0, 15));
        top.add(form);
        top.add(Box.createVerticalStrut(8));
        calcBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
        top.add(calcBtn);
        top.add(Box.createVerticalStrut(6));
        top.add(resultLabel);

        scheduleModel = readOnlyModel(new String[]{"Month", "Payment", "Interest", "To Loan", "Balance Left"});
        JScrollPane scroll = new JScrollPane(new JTable(scheduleModel));
        scroll.setBorder(BorderFactory.createEmptyBorder(0, 15, 0, 15));

        JPanel panel = new JPanel(new BorderLayout());
        panel.add(top, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    // --------------------------------------------------------- COMPARE TAB
    static JPanel buildCompareTab() {
        compareModel = readOnlyModel(new String[]{"Bank", "Rate %", "Monthly", "Total Interest", "Total Paid"});
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));
        panel.add(new JLabel("<html>Every bank in your list, cheapest monthly payment first. "
                + "Press CALCULATE on the Loan tab to update.</html>"), BorderLayout.NORTH);
        panel.add(new JScrollPane(new JTable(compareModel)), BorderLayout.CENTER);
        return panel;
    }

    // ----------------------------------------------------------- BANKS TAB
    static JPanel buildBanksTab() {
        JTable banksTable = new JTable(banksModel);
        JButton addBtn = new JButton("Add Bank");
        JButton removeBtn = new JButton("Remove Selected");

        addBtn.addActionListener(e -> {
            stopEditing(banksTable);
            banksModel.addRow(new Object[]{"New Bank", "10.0"});
            int last = banksModel.getRowCount() - 1;
            banksTable.setRowSelectionInterval(last, last);
            banksTable.editCellAt(last, 0);
        });
        removeBtn.addActionListener(e -> {
            stopEditing(banksTable);
            int[] rows = banksTable.getSelectedRows();
            for (int i = rows.length - 1; i >= 0; i--) banksModel.removeRow(rows[i]);
        });

        JPanel buttons = new JPanel(new GridLayout(1, 2, 10, 0));
        buttons.add(addBtn);
        buttons.add(removeBtn);

        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));
        panel.add(new JLabel("<html>Add any bank and its interest rate. Double-click a cell to edit. "
                + "Changes are saved automatically to " + BANKS_FILE + ".<br>"
                + "The starting rates are only examples - replace them with the rates you were quoted.</html>"),
                BorderLayout.NORTH);
        panel.add(new JScrollPane(banksTable), BorderLayout.CENTER);
        panel.add(buttons, BorderLayout.SOUTH);
        return panel;
    }

    static void stopEditing(JTable t) {
        if (t.isEditing()) t.getCellEditor().stopCellEditing();
    }

    // ------------------------------------------------------------ BANK LIST
    static List<Bank> getBanks() {
        List<Bank> list = new ArrayList<>();
        for (int i = 0; i < banksModel.getRowCount(); i++) {
            String name = String.valueOf(banksModel.getValueAt(i, 0)).trim();
            try {
                double rate = num(String.valueOf(banksModel.getValueAt(i, 1)));
                if (!name.isEmpty() && rate >= 0) list.add(new Bank(name, rate));
            } catch (NumberFormatException ignored) {
                // skip rows with an invalid rate
            }
        }
        return list;
    }

    static void loadBanks() {
        boolean loaded = false;
        Path p = Paths.get(BANKS_FILE);
        if (Files.exists(p)) {
            try {
                for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                    int i = line.lastIndexOf(';');
                    if (i <= 0) continue;
                    String name = line.substring(0, i).trim();
                    if (!name.isEmpty()) banksModel.addRow(new Object[]{name, line.substring(i + 1).trim()});
                }
                loaded = true;
            } catch (IOException ignored) {
                // fall back to examples below
            }
        }
        if (!loaded) {
            banksModel.addRow(new Object[]{"Nedbank", "11.5"});
            banksModel.addRow(new Object[]{"Capitec", "13.0"});
            banksModel.addRow(new Object[]{"Tyme", "15.5"});
        }
    }

    static void saveBanks() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < banksModel.getRowCount(); i++) {
            sb.append(banksModel.getValueAt(i, 0)).append(';')
                    .append(banksModel.getValueAt(i, 1)).append(System.lineSeparator());
        }
        try {
            Files.write(Paths.get(BANKS_FILE), sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // not fatal - the list just won't be remembered next time
        }
    }

    static void refreshCombo() {
        if (bankCombo == null) return;
        Object previous = bankCombo.getSelectedItem();
        String previousName = previous instanceof Bank ? ((Bank) previous).name : null;

        refreshingBankCombo = true;
        try {
            bankCombo.removeAllItems();
            bankCombo.addItem("Custom rate");
            Bank reselect = null;
            for (Bank b : getBanks()) {
                bankCombo.addItem(b);
                if (b.name.equals(previousName)) reselect = b;
            }
            if (reselect != null) {
                bankCombo.setSelectedItem(reselect);
                rateField.setText(String.valueOf(reselect.rate));
            } else {
                bankCombo.setSelectedIndex(0);
            }
        } finally {
            refreshingBankCombo = false;
        }
    }

    // ---------------------------------------------------------- CALCULATION
    static void calculate() {
        double carPrice, deposit, annualRate, balloon, extra, salary, otherDebt;
        int years;
        try {
            carPrice = num(loanField.getText());
            deposit = num(depositField.getText());
            annualRate = num(rateField.getText());
            years = Integer.parseInt(yearsField.getText().trim());
            balloon = num(balloonField.getText());
            extra = num(extraField.getText());
            salary = num(salaryField.getText());
            otherDebt = num(debtField.getText());
        } catch (NumberFormatException ex) {
            resultLabel.setText("<html>Fill ALL boxes with numbers only (Years must be a whole number).</html>");
            return;
        }

        double P = carPrice - deposit; // amount financed
        int n = years * 12;
        String error = null;
        if (P <= 0) error = "Deposit must be less than the car price.";
        else if (years <= 0) error = "Years must be at least 1.";
        else if (annualRate < 0) error = "Interest rate cannot be negative.";
        else if (balloon < 0 || balloon > P) error = "Balloon must be between 0 and the amount financed.";
        else if (extra < 0) error = "Extra payment cannot be negative.";
        if (error != null) {
            resultLabel.setText("<html>" + error + "</html>");
            return;
        }

        double r = annualRate / 12 / 100;
        double monthly = monthlyPayment(P, balloon, annualRate, n);

        // Compare every bank in the list (plus the rate you typed)
        List<Quote> quotes = new ArrayList<>();
        quotes.add(makeQuote("Your rate", annualRate, P, balloon, n));
        Quote cheapest = null;
        for (Bank b : getBanks()) {
            Quote q = makeQuote(b.name, b.rate, P, balloon, n);
            quotes.add(q);
            if (cheapest == null || q.monthly < cheapest.monthly) cheapest = q;
        }
        quotes.sort(Comparator.comparingDouble(q -> q.monthly));
        compareModel.setRowCount(0);
        for (Quote q : quotes) {
            compareModel.addRow(new Object[]{q.name, q.rate,
                    "R" + String.format("%.2f", q.monthly),
                    "R" + String.format("%.0f", q.interest),
                    "R" + String.format("%.0f", q.total)});
        }

        // Extra payment: simulate until balance reaches the balloon
        double totalInterestNormal = monthly * n + balloon - P;
        double balance = P, totalInterestExtra = 0;
        int monthsWithExtra = 0;
        while (balance > balloon + 0.005 && monthsWithExtra < 1200) {
            double interest = balance * r;
            double principal = monthly + extra - interest;
            if (principal <= 0) break;
            if (balance - principal < balloon) principal = balance - balloon; // last month
            balance -= principal;
            totalInterestExtra += interest;
            monthsWithExtra++;
        }
        int monthsSaved = Math.max(0, n - monthsWithExtra);
        double interestSaved = Math.max(0, totalInterestNormal - totalInterestExtra);

        // Affordability
        double left = salary - otherDebt - monthly;
        String trap;
        if (monthly > salary * 0.30) trap = "DEBT TRAP! Over 30% of salary";
        else if (left < 1000) trap = "DEBT TRAP! Only R" + String.format("%.0f", left) + " left";
        else trap = "SAFE - You can afford it";

        String cheapestText = cheapest == null ? "No banks in your list yet (see Manage Banks)"
                : "Cheapest bank: " + cheapest.name + " (" + cheapest.rate + "%) R"
                + String.format("%.2f", cheapest.monthly) + "/month";

        resultLabel.setText("<html><b>Your Monthly: R" + String.format("%.2f", monthly)
                + " | Balloon at end: R" + String.format("%.0f", balloon)
                + "<br>" + cheapestText
                + "<br>With Extra R" + String.format("%.0f", extra) + "/month: Save " + monthsSaved
                + " months, Save R" + String.format("%.0f", interestSaved) + " interest"
                + "<br>Left after payment: R" + String.format("%.2f", left) + " - " + trap
                + "</b></html>");

        // Full amortization schedule
        scheduleModel.setRowCount(0);
        double bal = P;
        for (int month = 1; month <= n; month++) {
            double interest = bal * r;
            double principal = monthly - interest;
            bal = Math.max(0, bal - principal);
            scheduleModel.addRow(new Object[]{month,
                    "R" + String.format("%.2f", monthly),
                    "R" + String.format("%.2f", interest),
                    "R" + String.format("%.2f", principal),
                    "R" + String.format("%.2f", bal)});
        }
    }

    static Quote makeQuote(String name, double rate, double principal, double balloon, int n) {
        double monthly = monthlyPayment(principal, balloon, rate, n);
        double total = monthly * n + balloon;
        return new Quote(name, rate, monthly, total - principal, total);
    }

    /**
     * Level monthly payment where `balloon` is still owed after n payments.
     * The balloon is discounted to present value, so interest keeps accruing on it.
     */
    static double monthlyPayment(double principal, double balloon, double annualRate, int n) {
        double r = annualRate / 12 / 100;
        if (r == 0) return (principal - balloon) / n; // avoids divide-by-zero
        double pow = Math.pow(1 + r, n);
        double financedPortion = principal - balloon / pow;
        return financedPortion * r * pow / (pow - 1);
    }

    /** Parses a number, accepting both 11.5 and 11,5. */
    static double num(String s) {
        return Double.parseDouble(s.trim().replace(',', '.'));
    }

    // ------------------------------------------------------------ SAVE FILE
    static void saveLoan(JFrame window) {
        String line = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                + " | Bank " + bankCombo.getSelectedItem()
                + " | Car R" + loanField.getText() + " | Deposit R" + depositField.getText()
                + " | Rate " + rateField.getText() + "% | Years " + yearsField.getText()
                + " | Balloon R" + balloonField.getText() + " | Salary R" + salaryField.getText();
        try (FileWriter fw = new FileWriter(SAVE_FILE, StandardCharsets.UTF_8, true)) {
            fw.write(line + System.lineSeparator());
            JOptionPane.showMessageDialog(window, "Saved! Check " + SAVE_FILE);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(window, "Save failed: " + ex.getMessage());
        }
    }

    static void showHistory(JFrame window) {
        StringBuilder all = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new FileReader(SAVE_FILE, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) all.append(line).append('\n');
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(window, "No saved loans yet. Click Save first.");
            return;
        }
        if (all.length() == 0) all.append("No saved loans yet.");
        JTextArea area = new JTextArea(all.toString(), 15, 60);
        area.setEditable(false);
        JOptionPane.showMessageDialog(window, new JScrollPane(area), "Saved Loans",
                JOptionPane.INFORMATION_MESSAGE);
    }

    // -------------------------------------------------------------- HELPERS
    static DefaultTableModel readOnlyModel(String[] cols) {
        return new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
    }

    static JTextField addInput(JPanel form, String labelText, String defaultVal) {
        form.add(new JLabel(labelText));
        JTextField f = new JTextField(defaultVal);
        form.add(f);
        return f;
    }
}