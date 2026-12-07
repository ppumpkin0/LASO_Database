import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

final class ManagementDialog extends JDialog {
    private record Column(String key, String label) {}
    private record Field(String key, String label) {}

    @FunctionalInterface
    private interface Loader {
        List<Map<String, String>> load(Database database) throws SQLException;
    }

    @FunctionalInterface
    private interface Saver {
        void save(Database database, Map<String, String> values, int id, boolean creating) throws SQLException;
    }

    @FunctionalInterface
    private interface Deleter {
        boolean delete(Database database, int id) throws SQLException;
    }

    private record TableSpec(String title, String key, List<Column> columns,
                             List<Field> createFields, List<Field> editFields,
                             Loader loader, Saver saver, Deleter deleter) {}

    private final JTabbedPane tabs = new JTabbedPane();
    private final List<DataTab> dataTabs = new ArrayList<>();

    ManagementDialog(JFrame owner) {
        super(owner, "LASO Management & Reports", true);
        for (TableSpec spec : tableSpecs()) {
            DataTab tab = new DataTab(spec);
            dataTabs.add(tab);
            tabs.addTab(spec.title(), tab);
        }
        tabs.addChangeListener(event -> refreshSelected());
        JButton refresh = new JButton("Refresh");
        JButton close = new JButton("Close");
        refresh.addActionListener(event -> refreshSelected());
        close.addActionListener(event -> dispose());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        actions.add(refresh);
        actions.add(close);
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        content.add(tabs, BorderLayout.CENTER);
        content.add(actions, BorderLayout.SOUTH);
        setContentPane(content);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1100, 620);
        setLocationRelativeTo(owner);
        refreshSelected();
    }

    private void refreshSelected() {
        int index = tabs.getSelectedIndex();
        if (index >= 0) {
            dataTabs.get(index).refresh();
        }
    }

    private final class DataTab extends JPanel {
        private final TableSpec spec;
        private final DefaultTableModel model;
        private final JTable table;
        private final JLabel message = new JLabel(" ");
        private final JButton add = new JButton("Add");
        private final JButton edit = new JButton("Edit");
        private final JButton delete = new JButton("Delete");
        private final List<Map<String, String>> rows = new ArrayList<>();
        private boolean loading;

        private DataTab(TableSpec spec) {
            super(new BorderLayout(0, 8));
            this.spec = spec;
            String[] headings = spec.columns().stream().map(Column::label).toArray(String[]::new);
            model = new DefaultTableModel(headings, 0) {
                @Override public boolean isCellEditable(int row, int column) {
                    return false;
                }
            };
            table = new JTable(model);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            JScrollPane scroll = new JScrollPane(table);
            JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING));
            controls.add(add);
            controls.add(edit);
            controls.add(delete);
            add(controls, BorderLayout.NORTH);
            add(scroll, BorderLayout.CENTER);
            add(message, BorderLayout.SOUTH);
            add.addActionListener(event -> editRow(true));
            edit.addActionListener(event -> editRow(false));
            delete.addActionListener(event -> deleteRow());
            table.getSelectionModel().addListSelectionListener(event -> updateButtons());
            updateButtons();
        }

        private void refresh() {
            if (loading) {
                return;
            }
            setLoading(true);
            message.setText("Loading…");
            new SwingWorker<List<Map<String, String>>, Void>() {
                @Override protected List<Map<String, String>> doInBackground() throws SQLException {
                    try (Database database = new Database()) {
                        return spec.loader().load(database);
                    }
                }

                @Override protected void done() {
                    try {
                        rows.clear();
                        rows.addAll(get());
                        model.setRowCount(0);
                        for (Map<String, String> row : rows) {
                            model.addRow(spec.columns().stream().map(column -> display(row.get(column.key())))
                                    .toArray());
                        }
                        message.setText(rows.size() + (rows.size() == 1 ? " record" : " records"));
                    } catch (ExecutionException failure) {
                        message.setText("Could not load " + spec.title().toLowerCase() + ".");
                        showFailure("Could not load " + spec.title().toLowerCase() + ".", failure);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    } finally {
                        setLoading(false);
                    }
                }
            }.execute();
        }

        private void editRow(boolean creating) {
            int selected = table.getSelectedRow();
            if (!creating && selected < 0) {
                return;
            }
            Map<String, String> original = creating ? Map.of() : rows.get(table.convertRowIndexToModel(selected));
            List<Field> fields = creating ? spec.createFields() : spec.editFields();
            Map<String, String> values = showForm(spec.title(), fields, original);
            if (values == null) {
                return;
            }
            int id = creating ? 0 : parseInt(original.get(spec.key()), spec.key());
            setLoading(true);
            message.setText("Saving…");
            new SwingWorker<Void, Void>() {
                @Override protected Void doInBackground() throws SQLException {
                    try (Database database = new Database()) {
                        spec.saver().save(database, values, id, creating);
                    }
                    return null;
                }

                @Override protected void done() {
                    boolean saved = false;
                    try {
                        get();
                        saved = true;
                    } catch (ExecutionException failure) {
                        message.setText("Could not save " + spec.title().toLowerCase() + ".");
                        showFailure("Could not save " + spec.title().toLowerCase() + ".", failure);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    } finally {
                        setLoading(false);
                    }
                    if (saved) {
                        refresh();
                    }
                }
            }.execute();
        }

        private void deleteRow() {
            int selected = table.getSelectedRow();
            if (selected < 0 || spec.deleter() == null) {
                return;
            }
            Map<String, String> row = rows.get(table.convertRowIndexToModel(selected));
            int answer = JOptionPane.showConfirmDialog(this,
                    "Delete this " + spec.title().toLowerCase() + " record?",
                    "Confirm delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.YES_OPTION) {
                return;
            }
            int id = parseInt(row.get(spec.key()), spec.key());
            setLoading(true);
            message.setText("Deleting…");
            new SwingWorker<Boolean, Void>() {
                @Override protected Boolean doInBackground() throws SQLException {
                    try (Database database = new Database()) {
                        return spec.deleter().delete(database, id);
                    }
                }

                @Override protected void done() {
                    boolean deleted = false;
                    try {
                        if (!get()) {
                            throw new SQLException("The record no longer exists.");
                        }
                        deleted = true;
                    } catch (ExecutionException failure) {
                        message.setText("Could not delete the selected record.");
                        showFailure("Could not delete the selected record.", failure);
                    } catch (SQLException failure) {
                        message.setText("Could not delete the selected record.");
                        JOptionPane.showMessageDialog(DataTab.this, failure.getMessage(),
                                "LASO Management", JOptionPane.ERROR_MESSAGE);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    } finally {
                        setLoading(false);
                    }
                    if (deleted) {
                        refresh();
                    }
                }
            }.execute();
        }

        private void setLoading(boolean value) {
            loading = value;
            updateButtons();
        }

        private void updateButtons() {
            boolean selected = table.getSelectedRow() >= 0;
            add.setEnabled(!loading && spec.saver() != null);
            edit.setEnabled(!loading && selected && spec.saver() != null);
            delete.setEnabled(!loading && selected && spec.deleter() != null);
        }
    }

    private static Map<String, String> showForm(String title, List<Field> fields,
                                                 Map<String, String> original) {
        JPanel panel = new JPanel(new GridLayout(fields.size(), 2, 8, 8));
        Map<String, JTextField> inputs = new LinkedHashMap<>();
        for (Field field : fields) {
            JTextField input = new JTextField(display(original.get(field.key())), 28);
            inputs.put(field.key(), input);
            panel.add(new JLabel(field.label()));
            panel.add(input);
        }
        int answer = JOptionPane.showConfirmDialog(null, panel, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return null;
        }
        Map<String, String> values = new LinkedHashMap<>();
        inputs.forEach((key, input) -> values.put(key, input.getText().strip()));
        return values;
    }

    private static List<TableSpec> tableSpecs() {
        List<TableSpec> specs = new ArrayList<>();
        specs.add(new TableSpec("Members", "studentid",
                columns("studentid", "Student ID", "name", "Name", "email", "Email",
                        "phoneNumber", "Phone"),
                fields("studentid", "Student ID", "name", "Name", "email", "Email",
                        "phoneNumber", "Phone"),
                fields("name", "Name", "email", "Email", "phoneNumber", "Phone"),
                Database::getMembers,
                (db, v, id, creating) -> {
                    String name = required(v, "name");
                    String email = required(v, "email");
                    String phone = required(v, "phoneNumber");
                    validateMember(name, email, phone);
                    if (creating) {
                        int studentId = integer(v, "studentid");
                        if (studentId <= 0) {
                            throw new IllegalArgumentException("Student ID must be positive.");
                        }
                        db.insertMember(Integer.toString(studentId), name, email, phone);
                    } else {
                        requireUpdated(db.updateMember(id, name, email, phone));
                    }
                }, (db, id) -> db.deleteMember(id)));

        specs.add(new TableSpec("Officers", "officerid",
                columns("officerid", "Officer ID", "studentid", "Student ID",
                        "name", "Member", "position", "Position"),
                fields("studentid", "Member student ID", "position", "Position"),
                fields("position", "Position"),
                Database::getOfficers,
                (db, v, id, creating) -> {
                    if (creating) {
                        db.insertOfficer(integer(v, "studentid"), required(v, "position"));
                    } else {
                        requireUpdated(db.updateOfficerPosition(id, required(v, "position")));
                    }
                }, Database::deleteOfficer));

        specs.add(new TableSpec("Fundraisers", "fundraiserid",
                columns("fundraiserid", "ID", "eventid", "Event ID", "name", "Name",
                        "description", "Description", "supplies", "Supplies", "goal", "Goal",
                        "raised", "Raised", "date", "Date", "soldItems", "Items sold"),
                fields("eventid", "Event ID", "name", "Name", "description", "Description",
                        "supplies", "Supplies", "goal", "Goal", "raised", "Raised",
                        "date", "Date (YYYY-MM-DD)", "soldItems", "Items sold"),
                fields("eventid", "Event ID", "name", "Name", "description", "Description",
                        "supplies", "Supplies", "goal", "Goal", "raised", "Raised",
                        "date", "Date (YYYY-MM-DD)", "soldItems", "Items sold"),
                Database::getFundraisers,
                (db, v, id, creating) -> {
                    int eventId = integer(v, "eventid");
                    String name = required(v, "name");
                    String description = optional(v, "description");
                    String supplies = optional(v, "supplies");
                    BigDecimal goal = money(v, "goal");
                    BigDecimal raised = money(v, "raised");
                    LocalDate date = date(v, "date");
                    String soldItems = optional(v, "soldItems");
                    if (creating) {
                        db.insertFundraiser(eventId, name, description, supplies, goal.doubleValue(),
                                raised.doubleValue(), date, soldItems);
                    } else {
                        requireUpdated(db.updateFundraiser(id, eventId, name, description, supplies,
                                goal.doubleValue(), raised.doubleValue(), date, soldItems));
                    }
                }, Database::deleteFundraiser));

        specs.add(new TableSpec("Purchases", "purchaseid",
                columns("purchaseid", "ID", "fundraiserid", "Fundraiser ID", "budgetid", "Noche budget ID",
                        "item", "Item", "quantity", "Quantity", "unit_cost", "Unit cost",
                        "sold_quantity", "Sold", "purchase_date", "Purchase date",
                        "vendor", "Vendor", "notes", "Notes"),
                fields("fundraiserid", "Fundraiser ID (optional)", "budgetid", "Noche budget ID (optional)",
                        "item", "Item", "quantity", "Quantity", "unit_cost", "Unit cost",
                        "sold_quantity", "Quantity sold", "purchase_date", "Purchase date (YYYY-MM-DD)",
                        "vendor", "Vendor", "notes", "Notes"),
                fields("fundraiserid", "Fundraiser ID (optional)", "budgetid", "Noche budget ID (optional)",
                        "item", "Item", "quantity", "Quantity", "unit_cost", "Unit cost",
                        "sold_quantity", "Quantity sold", "purchase_date", "Purchase date (YYYY-MM-DD)",
                        "vendor", "Vendor", "notes", "Notes"),
                Database::getPurchases,
                (db, v, id, creating) -> {
                    Integer fundraiserId = optionalInteger(v, "fundraiserid");
                    Integer budgetId = optionalInteger(v, "budgetid");
                    String item = required(v, "item");
                    int quantity = nonNegativeInteger(v, "quantity");
                    BigDecimal unitCost = money(v, "unit_cost");
                    int sold = nonNegativeInteger(v, "sold_quantity");
                    if (sold > quantity) {
                        throw new IllegalArgumentException("Quantity sold cannot exceed the purchase quantity.");
                    }
                    LocalDate purchased = date(v, "purchase_date");
                    String vendor = optional(v, "vendor");
                    String notes = optional(v, "notes");
                    if (creating) {
                        db.insertPurchase(fundraiserId, budgetId, item, quantity, unitCost, sold,
                                purchased, vendor, notes);
                    } else {
                        requireUpdated(db.updatePurchase(id, fundraiserId, budgetId, item, quantity,
                                unitCost, sold, purchased, vendor, notes));
                    }
                }, Database::deletePurchase));

        specs.add(new TableSpec("Expenses", "expenseid",
                columns("expenseid", "ID", "studentid", "Member ID", "eventid", "Event ID",
                        "committeeid", "Committee ID", "budgetid", "Noche budget ID",
                        "description", "Description", "vendor", "Vendor", "amount", "Amount",
                        "expense_date", "Date"),
                fields("studentid", "Member ID (optional)", "eventid", "Event ID (optional)",
                        "committeeid", "Committee ID (optional)", "budgetid", "Noche budget ID (optional)",
                        "description", "Description", "vendor", "Vendor", "amount", "Amount",
                        "expense_date", "Date (YYYY-MM-DD)"),
                fields("studentid", "Member ID (optional)", "eventid", "Event ID (optional)",
                        "committeeid", "Committee ID (optional)", "budgetid", "Noche budget ID (optional)",
                        "description", "Description", "vendor", "Vendor", "amount", "Amount",
                        "expense_date", "Date (YYYY-MM-DD)"),
                Database::getExpenses,
                (db, v, id, creating) -> {
                    Integer memberId = optionalInteger(v, "studentid");
                    Integer eventId = optionalInteger(v, "eventid");
                    Integer committeeId = optionalInteger(v, "committeeid");
                    Integer budgetId = optionalInteger(v, "budgetid");
                    String description = required(v, "description");
                    String vendor = optional(v, "vendor");
                    BigDecimal amount = money(v, "amount");
                    LocalDate date = date(v, "expense_date");
                    if (creating) {
                        db.insertExpense(memberId, eventId, committeeId, budgetId,
                                description, vendor, amount, date);
                    } else {
                        requireUpdated(db.updateExpense(id, memberId, eventId, committeeId, budgetId,
                                description, vendor, amount, date));
                    }
                }, Database::deleteExpense));

        specs.add(new TableSpec("Reimbursements", "reimbursementid",
                columns("reimbursementid", "ID", "expenseid", "Expense ID", "requested_by", "Requested by",
                        "request_date", "Request date", "status", "Status", "approved_by", "Approved by",
                        "paid_date", "Paid date", "amount", "Amount", "description", "Expense"),
                fields("expenseid", "Expense ID", "requested_by", "Requested by member ID",
                        "request_date", "Request date (YYYY-MM-DD)", "status", "Status (Pending/Approved/Rejected/Paid)",
                        "approved_by", "Approved by member ID (optional)", "paid_date", "Paid date (optional)",
                        "notes", "Notes"),
                fields("expenseid", "Expense ID", "requested_by", "Requested by member ID",
                        "request_date", "Request date (YYYY-MM-DD)", "status", "Status (Pending/Approved/Rejected/Paid)",
                        "approved_by", "Approved by member ID (optional)", "paid_date", "Paid date (optional)",
                        "notes", "Notes"),
                Database::getReimbursements,
                (db, v, id, creating) -> {
                    int expenseId = integer(v, "expenseid");
                    int requester = integer(v, "requested_by");
                    LocalDate requested = date(v, "request_date");
                    String status = reimbursementStatus(v);
                    Integer approver = optionalInteger(v, "approved_by");
                    LocalDate paid = optionalDate(v, "paid_date");
                    if ("Paid".equals(status) && paid == null) {
                        throw new IllegalArgumentException("Enter a paid date when status is Paid.");
                    }
                    if (paid != null && paid.isBefore(requested)) {
                        throw new IllegalArgumentException("Paid date cannot be before the request date.");
                    }
                    String notes = optional(v, "notes");
                    if (creating) {
                        db.insertReimbursement(expenseId, requester, requested, status, approver, paid, notes);
                    } else {
                        requireUpdated(db.updateReimbursement(id, expenseId, requester, requested,
                                status, approver, paid, notes));
                    }
                }, Database::deleteReimbursement));

        specs.add(new TableSpec("Noche Latina Budgets", "budgetid",
                columns("budgetid", "ID", "event_year", "Year", "category", "Category",
                        "planned_amount", "Planned", "actual_amount", "Actual", "notes", "Notes"),
                fields("event_year", "Event year", "category", "Category",
                        "planned_amount", "Planned amount", "notes", "Notes"),
                fields("event_year", "Event year", "category", "Category",
                        "planned_amount", "Planned amount", "notes", "Notes"),
                Database::getNocheLatinaBudgets,
                (db, v, id, creating) -> {
                    int year = integer(v, "event_year");
                    if (year < 1000 || year > 9999) {
                        throw new IllegalArgumentException("Event year must be from 1000 to 9999.");
                    }
                    String category = required(v, "category");
                    BigDecimal planned = money(v, "planned_amount");
                    String notes = optional(v, "notes");
                    if (creating) {
                        db.insertNocheLatinaBudget(year, category, planned, notes);
                    } else {
                        requireUpdated(db.updateNocheLatinaBudget(id, year, category, planned, notes));
                    }
                }, Database::deleteNocheLatinaBudget));

        specs.add(new TableSpec("Committees", "committeeid",
                columns("committeeid", "ID", "name", "Name", "description", "Description",
                        "chair_studentid", "Chair member ID", "chair_name", "Chair"),
                fields("name", "Name", "description", "Description",
                        "chair_studentid", "Chair member ID (optional)"),
                fields("name", "Name", "description", "Description",
                        "chair_studentid", "Chair member ID (optional)"),
                Database::getCommittees,
                (db, v, id, creating) -> {
                    String name = required(v, "name");
                    String description = optional(v, "description");
                    Integer chair = optionalInteger(v, "chair_studentid");
                    if (creating) {
                        db.insertCommittee(name, description, chair);
                    } else {
                        requireUpdated(db.updateCommittee(id, name, description, chair));
                    }
                }, Database::deleteCommittee));

        specs.add(new TableSpec("Committee Members", "committee_member_id",
                columns("committee_member_id", "ID", "committee_name", "Committee",
                        "committeeid", "Committee ID", "member_name", "Member",
                        "studentid", "Student ID", "role", "Role", "joined_date", "Joined"),
                fields("committeeid", "Committee ID", "studentid", "Student ID", "role", "Role",
                        "joined_date", "Joined date (YYYY-MM-DD)"),
                fields("committeeid", "Committee ID", "studentid", "Student ID", "role", "Role",
                        "joined_date", "Joined date (YYYY-MM-DD)"),
                Database::getCommitteeMembers,
                (db, v, id, creating) -> {
                    int committeeId = integer(v, "committeeid");
                    int studentId = integer(v, "studentid");
                    String role = required(v, "role");
                    LocalDate joined = date(v, "joined_date");
                    if (creating) {
                        db.insertCommitteeMember(committeeId, studentId, role, joined);
                    } else {
                        requireUpdated(db.updateCommitteeMember(id, committeeId, studentId, role, joined));
                    }
                }, Database::deleteCommitteeMember));

        specs.add(new TableSpec("Tasks", "taskid",
                columns("taskid", "ID", "committee_name", "Committee", "title", "Title",
                        "description", "Description", "assignee", "Assigned to",
                        "assigned_studentid", "Member ID", "due_date", "Due date", "status", "Status"),
                fields("committeeid", "Committee ID", "title", "Title", "description", "Description",
                        "assigned_studentid", "Assigned member ID (optional)", "due_date", "Due date (optional)",
                        "status", "Status"),
                fields("committeeid", "Committee ID", "title", "Title", "description", "Description",
                        "assigned_studentid", "Assigned member ID (optional)", "due_date", "Due date (optional)",
                        "status", "Status"),
                Database::getTasks,
                (db, v, id, creating) -> {
                    int committeeId = integer(v, "committeeid");
                    String title = required(v, "title");
                    String description = optional(v, "description");
                    Integer assignee = optionalInteger(v, "assigned_studentid");
                    LocalDate due = optionalDate(v, "due_date");
                    String status = required(v, "status");
                    if (creating) {
                        db.insertTask(committeeId, title, description, assignee, due, status);
                    } else {
                        requireUpdated(db.updateTask(id, committeeId, title, description, assignee, due, status));
                    }
                }, Database::deleteTask));

        specs.add(report("Attendance Ranking", "studentid",
                columns("studentid", "Student ID", "name", "Member", "attendance_count", "Events attended"),
                Database::getAttendanceRanking));
        specs.add(report("Spending Report", "event_id",
                columns("event_id", "Event ID", "event_name", "Event", "category", "Spending type",
                        "total_spent", "Total spent"),
                Database::getSpendingReport));
        specs.add(report("Noche Latina Spending", "event_year",
                columns("event_year", "Year", "category", "Category",
                        "planned_amount", "Planned", "actual_amount", "Actual"),
                Database::getNocheLatinaSpendingReport));
        return specs;
    }

    private static TableSpec report(String title, String key, List<Column> columns, Loader loader) {
        return new TableSpec(title, key, columns, List.of(), List.of(), loader, null, null);
    }

    private static List<Column> columns(String... pairs) {
        List<Column> columns = new ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2) {
            columns.add(new Column(pairs[i], pairs[i + 1]));
        }
        return List.copyOf(columns);
    }

    private static List<Field> fields(String... pairs) {
        List<Field> fields = new ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2) {
            fields.add(new Field(pairs[i], pairs[i + 1]));
        }
        return List.copyOf(fields);
    }

    private static String display(String value) {
        return value == null ? "" : value;
    }

    private static String required(Map<String, String> values, String key) {
        String value = values.getOrDefault(key, "").strip();
        if (value.isEmpty()) {
            throw new IllegalArgumentException(key + " is required.");
        }
        return value;
    }

    private static String optional(Map<String, String> values, String key) {
        String value = values.getOrDefault(key, "").strip();
        return value.isEmpty() ? null : value;
    }

    private static void validateMember(String name, String email, String phone) {
        if (name.length() > 50) {
            throw new IllegalArgumentException("Member name must be at most 50 characters.");
        }
        if (email.length() > 50 || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            throw new IllegalArgumentException("Enter a valid email address of up to 50 characters.");
        }
        if (phone.length() > 15 || !phone.matches("[+()0-9 .-]*[0-9][+()0-9 .-]*")) {
            throw new IllegalArgumentException("Enter a valid phone number of up to 15 characters.");
        }
    }

    private static String reimbursementStatus(Map<String, String> values) {
        String entered = required(values, "status");
        for (String status : List.of("Pending", "Approved", "Rejected", "Paid")) {
            if (status.equalsIgnoreCase(entered)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Status must be Pending, Approved, Rejected, or Paid.");
    }

    private static int integer(Map<String, String> values, String key) {
        try {
            return Integer.parseInt(required(values, key));
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException(key + " must be a whole number.", invalid);
        }
    }

    private static int parseInt(String value, String key) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("Invalid " + key + ".", invalid);
        }
    }

    private static int nonNegativeInteger(Map<String, String> values, String key) {
        int number = integer(values, key);
        if (number < 0) {
            throw new IllegalArgumentException(key + " cannot be negative.");
        }
        return number;
    }

    private static Integer optionalInteger(Map<String, String> values, String key) {
        String value = optional(values, key);
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException(key + " must be a whole number.", invalid);
        }
    }

    private static BigDecimal money(Map<String, String> values, String key) {
        try {
            BigDecimal amount = new BigDecimal(required(values, key));
            if (amount.signum() < 0 || amount.scale() > 2 || amount.precision() > 10) {
                throw new NumberFormatException();
            }
            return amount;
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException(key + " must be a non-negative amount with up to 2 decimals.",
                    invalid);
        }
    }

    private static LocalDate date(Map<String, String> values, String key) {
        try {
            return LocalDate.parse(required(values, key));
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException(key + " must use YYYY-MM-DD format.", invalid);
        }
    }

    private static LocalDate optionalDate(Map<String, String> values, String key) {
        String value = optional(values, key);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException(key + " must use YYYY-MM-DD format.", invalid);
        }
    }

    private static void requireUpdated(boolean updated) throws SQLException {
        if (!updated) {
            throw new SQLException("The record no longer exists.");
        }
    }

    private static void showFailure(String message, ExecutionException failure) {
        Throwable cause = failure.getCause();
        System.err.println(cause);
        JOptionPane.showMessageDialog(null,
                message + "\n" + (cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage()),
                "LASO Management", JOptionPane.ERROR_MESSAGE);
    }
}
