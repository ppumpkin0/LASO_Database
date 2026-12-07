import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import javax.swing.*;

public final class AttendanceApp {
    private record Member(int id, String name) {
        @Override public String toString() {
            return name + " (" + id + ")";
        }
    }

    private record Directory(List<LasoEvent> events, List<Member> members) {}

    private record RegistrationForm(int studentId, String name, String email, String phone) {}

    private interface AttendanceSource {
        List<LasoEvent> events() throws SQLException;
        LasoEvent saveEvent(LasoEvent event) throws SQLException;
        List<Member> members() throws SQLException;
        List<String> attendees(int eventId) throws SQLException;
        boolean checkIn(int studentId, int eventId) throws SQLException;
        Database.Registration register(RegistrationForm form, int eventId) throws SQLException;
    }

    private static final class MySqlAttendance implements AttendanceSource {
        @Override public List<LasoEvent> events() throws SQLException {
            try (Database database = new Database()) {
                return database.getEvents().stream().map(row -> new LasoEvent(
                        Integer.parseInt(row.get("eventid")), row.get("eventName"), LocalDate.parse(row.get("eventDate")),
                        row.get("eventLocation"), new BigDecimal(row.get("budget")), row.get("description"),
                        row.get("supplies"))).toList();
            }
        }

        @Override public LasoEvent saveEvent(LasoEvent event) throws SQLException {
            try (Database database = new Database()) {
                if (event.id() == 0) {
                    int id = database.insertEvent(event.name(), event.date(), event.location(),
                            event.budget().doubleValue(), event.description(), event.supplies());
                    return event.withId(id);
                }
                boolean updated = database.updateEvent(event.id(), event.name(), event.date(), event.location(),
                        event.budget().doubleValue(), event.description(), event.supplies());
                if (!updated) {
                    throw new SQLException("The event could not be updated.");
                }
                return event;
            }
        }

        @Override public List<String> attendees(int eventId) throws SQLException {
            try (Database database = new Database()) {
                return database.getAttendeesForEvent(eventId).stream().map(row -> row.get("name")).toList();
            }
        }

        @Override public List<Member> members() throws SQLException {
            try (Database database = new Database()) {
                return database.getMembers().stream().map(row -> new Member(
                        Integer.parseInt(row.get("studentid")), row.get("name"))).toList();
            }
        }

        @Override public boolean checkIn(int studentId, int eventId) throws SQLException {
            try (Database database = new Database()) {
                database.insertAttendance(studentId, eventId);
                return true;
            } catch (SQLException exception) {
                if (exception.getErrorCode() == 1062) { // MySQL duplicate key
                    return false;
                }
                throw exception;
            }
        }

        @Override public Database.Registration register(RegistrationForm form, int eventId) throws SQLException {
            try (Database database = new Database()) {
                return database.registerAndCheckIn(form.studentId(), form.name(), form.email(), form.phone(), eventId);
            }
        }
    }

    private static final class DemoAttendance implements AttendanceSource {
        private final List<Member> members = new ArrayList<>(List.of(new Member(1, "Demo Member A"),
                new Member(2, "Demo Member B"), new Member(3, "Demo Member C")));
        private final Set<String> emails = new HashSet<>(Set.of(
                "member-a@example.test", "member-b@example.test", "member-c@example.test"));
        private final Map<Integer, Set<Integer>> checkIns = new HashMap<>();
        private final Map<Integer, LasoEvent> demoEvents = new HashMap<>();
        private int nextEventId = 3;

        private DemoAttendance() {
            checkIns.put(1, new HashSet<>(Set.of(1, 2)));
            demoEvents.put(1, new LasoEvent(1, "General Body Meeting", LocalDate.of(2026, 12, 2),
                    "Student Center", new BigDecimal("40.00"), "General body meeting", "Sign-in sheets",
                    "Meeting", "Community & Connection", LocalTime.of(17, 30), LocalTime.of(19, 0), 35));
            demoEvents.put(2, new LasoEvent(2, "Community Service Meetup", LocalDate.of(2026, 12, 8),
                    "Campus Commons", new BigDecimal("0.00"), "Campus clean-up and service projects", "Gloves, bags",
                    "Community Service", "Cleaner Campus", LocalTime.of(9, 0), LocalTime.of(12, 0), 24));
            demoEvents.put(3, new LasoEvent(3, "Winter Fundraiser", LocalDate.of(2026, 12, 12),
                    "Student Union", new BigDecimal("125.00"), "Seasonal fundraiser for local partners",
                    "Tablecloths, donation box", "Fundraiser", "Warmth & Giving",
                    LocalTime.of(14, 0), LocalTime.of(17, 30), 60));
            nextEventId = 4;
        }

        @Override public synchronized List<LasoEvent> events() {
            return demoEvents.values().stream().sorted(EVENT_ORDER).toList();
        }

        @Override public synchronized LasoEvent saveEvent(LasoEvent event) throws SQLException {
            if (event.id() != 0 && !demoEvents.containsKey(event.id())) {
                throw new SQLException("Event no longer exists.");
            }
            LasoEvent saved = event.id() == 0 ? event.withId(nextEventId++) : event;
            demoEvents.put(saved.id(), saved);
            return saved;
        }

        @Override public synchronized List<Member> members() {
            return members.stream().sorted(Comparator.comparing(Member::name, String.CASE_INSENSITIVE_ORDER)).toList();
        }

        @Override public synchronized List<String> attendees(int eventId) {
            Set<Integer> present = checkIns.getOrDefault(eventId, Set.of());
            return members().stream().filter(member -> present.contains(member.id())).map(Member::name).toList();
        }

        @Override public synchronized boolean checkIn(int studentId, int eventId) {
            return checkIns.computeIfAbsent(eventId, id -> new HashSet<>()).add(studentId);
        }

        @Override public synchronized Database.Registration register(RegistrationForm form, int eventId) {
            for (Member member : members) {
                if (member.id() == form.studentId()) {
                    return new Database.Registration(Database.RegistrationStatus.STUDENT_EXISTS, member.name());
                }
            }
            if (!emails.add(form.email().toLowerCase(java.util.Locale.ROOT))) {
                return new Database.Registration(Database.RegistrationStatus.EMAIL_IN_USE, null);
            }
            members.add(new Member(form.studentId(), form.name()));
            checkIn(form.studentId(), eventId);
            return new Database.Registration(Database.RegistrationStatus.REGISTERED, form.name());
        }
    }

    private static final Comparator<LasoEvent> EVENT_ORDER = Comparator.comparing(LasoEvent::date)
            .thenComparingInt(LasoEvent::id);
    private final AttendanceSource source;
    private final boolean demo;
    private final JComboBox<LasoEvent> events = new JComboBox<>();
    private final JComboBox<Member> members = new JComboBox<>();
    private final DefaultListModel<String> attendeeNames = new DefaultListModel<>();
    private final JLabel status = new JLabel();
    private final JLabel eventDateDetail = new JLabel("Not selected");
    private final JLabel eventTypeDetail = new JLabel();
    private final JLabel themeDetail = new JLabel();
    private final JLabel startTimeDetail = new JLabel();
    private final JLabel endTimeDetail = new JLabel();
    private final JLabel expectedAttendanceDetail = new JLabel();
    private final JButton refresh = new JButton("Refresh");
    private final JButton manageEvents = new JButton("Manage events…");
    private final JButton manageRecords = new JButton("Manage LASO…");
    private final JButton checkIn = new JButton("Check in");
    private final JButton register = new JButton("Register & Check In…");
    private SwingWorker<List<String>, Void> attendeesTask;
    private boolean busy;

    private AttendanceApp(AttendanceSource source, boolean demo) {
        this.source = source;
        this.demo = demo;
        JFrame frame = new JFrame(demo ? "LASO Event Attendance (Demo)" : "LASO Event Attendance");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        JLabel title = new JLabel("Event Attendance");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        events.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focus) {
                JLabel renderer = (JLabel) super.getListCellRendererComponent(
                        list, value, index, selected, focus);
                if (value instanceof LasoEvent event) {
                    renderer.setText(index < 0 ? event.name() : event.name() + "  |  " + event.date());
                    renderer.setToolTipText(event.name() + " — " + event.date());
                }
                return renderer;
            }
        });
        members.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focus) {
                JLabel renderer = (JLabel) super.getListCellRendererComponent(
                        list, value, index, selected, focus);
                if (value == null && index < 0) {
                    renderer.setText("Select a member…");
                }
                return renderer;
            }
        });
        events.setMaximumRowCount(12);
        JLabel eventLabel = new JLabel("Event");
        eventLabel.setLabelFor(events);
        JPanel controls = new JPanel(new BorderLayout(8, 0));
        controls.add(eventLabel, BorderLayout.WEST);
        JPanel eventPicker = new JPanel(new BorderLayout(8, 0));
        eventPicker.add(events, BorderLayout.CENTER);
        JPanel eventDate = new JPanel(new BorderLayout(4, 0));
        eventDate.add(new JLabel("Date:"), BorderLayout.WEST);
        eventDate.add(eventDateDetail, BorderLayout.CENTER);
        eventPicker.add(eventDate, BorderLayout.EAST);
        controls.add(eventPicker, BorderLayout.CENTER);
        JPanel eventActions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
        eventActions.add(refresh);
        eventActions.add(manageEvents);
        if (!demo) {
            eventActions.add(manageRecords);
        }
        controls.add(eventActions, BorderLayout.EAST);
        JLabel memberLabel = new JLabel("Member");
        memberLabel.setLabelFor(members);
        JPanel checkInControls = new JPanel(new BorderLayout(8, 0));
        checkInControls.add(memberLabel, BorderLayout.WEST);
        checkInControls.add(members, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
        actions.add(checkIn);
        actions.add(register);
        checkInControls.add(actions, BorderLayout.EAST);
        JPanel details = new JPanel(new GridLayout(0, 4, 8, 4));
        details.setBorder(BorderFactory.createTitledBorder("Selected event details"));
        if (demo) {
            addDetail(details, "Event type", eventTypeDetail);
            addDetail(details, "Theme", themeDetail);
            addDetail(details, "Start", startTimeDetail);
            addDetail(details, "End", endTimeDetail);
            addDetail(details, "Expected attendance", expectedAttendanceDetail);
        }
        JPanel eventSelection = new JPanel(new BorderLayout(0, 8));
        eventSelection.add(controls, BorderLayout.NORTH);
        if (demo) {
            eventSelection.add(details, BorderLayout.CENTER);
        }
        JPanel header = new JPanel(new BorderLayout(0, 12));
        header.add(title, BorderLayout.NORTH);
        header.add(eventSelection, BorderLayout.CENTER);
        header.add(checkInControls, BorderLayout.SOUTH);
        content.add(header, BorderLayout.NORTH);

        JList<String> attendeeList = new JList<>(attendeeNames);
        attendeeList.getAccessibleContext().setAccessibleName("Attendees");
        JScrollPane attendeePane = new JScrollPane(attendeeList);
        attendeePane.setBorder(BorderFactory.createTitledBorder("Attendees"));
        content.add(attendeePane, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        footer.add(status);
        content.add(footer, BorderLayout.SOUTH);
        events.addActionListener(event -> {
            updateEventDetails((LasoEvent) events.getSelectedItem());
            if (!busy) {
                loadAttendees("");
            }
        });
        members.addActionListener(event -> updateControls());
        refresh.addActionListener(event -> loadEvents());
        manageEvents.addActionListener(event -> openEventEditor(frame));
        manageRecords.addActionListener(event -> new ManagementDialog(frame).setVisible(true));
        checkIn.addActionListener(event -> checkInSelectedMember());
        register.addActionListener(event -> {
            LasoEvent selected = (LasoEvent) events.getSelectedItem();
            if (selected != null && !busy) {
                new RegistrationDialog(frame, selected).setVisible(true);
            }
        });

        frame.setContentPane(content);
        frame.setMinimumSize(new Dimension(760, 360));
        frame.setSize(1100, 500);
        frame.setLocationRelativeTo(null);
        loadEvents();
        frame.setVisible(true);
    }

    private void loadEvents() {
        LasoEvent previous = (LasoEvent) events.getSelectedItem();
        cancelAttendeeLoad();
        attendeeNames.clear();
        setBusy(true);
        status.setText("Loading events and members…");
        new SwingWorker<Directory, Void>() {
            @Override protected Directory doInBackground() throws SQLException {
                return new Directory(source.events(), source.members());
            }

            @Override protected void done() {
                try {
                    Directory directory = get();
                    List<LasoEvent> available = directory.events();
                    LasoEvent selected = available.stream()
                            .filter(event -> previous != null && previous.id() == event.id())
                            .findFirst().orElse(available.isEmpty() ? null : available.getFirst());
                    var model = new DefaultComboBoxModel<>(available.toArray(LasoEvent[]::new));
                    model.setSelectedItem(selected);
                    events.setModel(model);
                    updateEventDetails(selected);
                    var memberModel = new DefaultComboBoxModel<>(directory.members().toArray(Member[]::new));
                    memberModel.setSelectedItem(null);
                    members.setModel(memberModel);
                    if (selected == null) {
                        status.setText("No events found.");
                    } else {
                        loadAttendees("");
                    }
                } catch (ExecutionException exception) {
                    events.setModel(new DefaultComboBoxModel<>());
                    members.setModel(new DefaultComboBoxModel<>());
                    showError("Could not load events and members. Check the database setup and refresh.", exception);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }

    private void openEventEditor(JFrame owner) {
        var available = new ArrayList<LasoEvent>();
        for (int index = 0; index < events.getItemCount(); index++) {
            available.add(events.getItemAt(index));
        }
        var editor = new EventEditor(owner, available, (LasoEvent) events.getSelectedItem(),
                source::saveEvent, demo);
        editor.setVisible(true);
        LasoEvent saved = editor.savedEvent();
        if (saved == null) {
            return;
        }
        available.removeIf(event -> event.id() == saved.id());
        available.add(saved);
        available.sort(EVENT_ORDER);
        var model = new DefaultComboBoxModel<>(available.toArray(LasoEvent[]::new));
        model.setSelectedItem(saved);
        events.setModel(model);
        updateEventDetails(saved);
        updateControls();
        loadAttendees("Event saved.");
    }

    private static void addDetail(JPanel panel, String labelText, JLabel value) {
        panel.add(new JLabel(labelText + ":"));
        panel.add(value);
    }

    private void updateEventDetails(LasoEvent event) {
        eventDateDetail.setText(event == null ? "Not selected" : event.date().toString());
        eventTypeDetail.setText(event == null || event.eventType().isBlank() ? "Not specified" : event.eventType());
        themeDetail.setText(event == null || event.theme().isBlank() ? "Not specified" : event.theme());
        startTimeDetail.setText(event == null || event.startTime() == null ? "Not specified" : event.startTime().toString());
        endTimeDetail.setText(event == null || event.endTime() == null ? "Not specified" : event.endTime().toString());
        expectedAttendanceDetail.setText(event == null || event.expectedAttendance() == null
                ? "Not specified" : event.expectedAttendance().toString());
    }

    private void checkInSelectedMember() {
        LasoEvent event = (LasoEvent) events.getSelectedItem();
        Member member = (Member) members.getSelectedItem();
        if (busy || event == null || member == null) {
            return;
        }
        cancelAttendeeLoad();
        setBusy(true);
        status.setText("Saving check-in…");
        new SwingWorker<Boolean, Void>() {
            @Override protected Boolean doInBackground() throws SQLException {
                return source.checkIn(member.id(), event.id());
            }

            @Override protected void done() {
                try {
                    String notice = get() ? "Checked in successfully: " + member.name() + "."
                            : "Already checked in: " + member.name() + ".";
                    members.setSelectedItem(null);
                    loadAttendees(notice);
                } catch (ExecutionException exception) {
                    showError("Could not check in this member. Refresh and try again.", exception);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        updateControls();
    }

    private void updateControls() {
        boolean hasEvent = events.getSelectedItem() != null;
        refresh.setEnabled(!busy);
        manageEvents.setEnabled(!busy);
        manageRecords.setEnabled(!demo && !busy);
        events.setEnabled(!busy && hasEvent);
        members.setEnabled(!busy && hasEvent && members.getItemCount() > 0);
        checkIn.setEnabled(members.isEnabled() && members.getSelectedItem() != null);
        register.setEnabled(!busy && hasEvent);
    }

    private void updateRegisteredMember(Member member, boolean select) {
        var options = new ArrayList<Member>();
        for (int index = 0; index < members.getItemCount(); index++) {
            Member existing = members.getItemAt(index);
            if (existing.id() != member.id()) {
                options.add(existing);
            }
        }
        options.add(member);
        options.sort(Comparator.comparing(Member::name, String.CASE_INSENSITIVE_ORDER));
        var model = new DefaultComboBoxModel<>(options.toArray(Member[]::new));
        model.setSelectedItem(select ? member : null);
        members.setModel(model);
        updateControls();
    }

    private final class RegistrationDialog extends JDialog {
        private final JTextField studentId = new JTextField(24);
        private final JTextField name = new JTextField(24);
        private final JTextField email = new JTextField(24);
        private final JTextField phone = new JTextField(24);
        private final JLabel feedback = new JLabel(" ");
        private final JButton save = new JButton("Register & Check In");
        private final JButton cancel = new JButton("Cancel");
        private final LasoEvent event;

        private RegistrationDialog(JFrame owner, LasoEvent event) {
            super(owner, "Register & Check In", true);
            this.event = event;
            JPanel form = new JPanel(new GridLayout(4, 2, 8, 8));
            addField(form, "TU student ID", studentId);
            addField(form, "Full name", name);
            addField(form, "Email", email);
            addField(form, "Phone number", phone);
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
            buttons.add(cancel);
            buttons.add(save);
            JPanel footer = new JPanel(new BorderLayout(0, 8));
            footer.add(feedback, BorderLayout.NORTH);
            footer.add(buttons, BorderLayout.SOUTH);
            JPanel content = new JPanel(new BorderLayout(0, 12));
            content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
            content.add(new JLabel(event.toString()), BorderLayout.NORTH);
            content.add(form, BorderLayout.CENTER);
            content.add(footer, BorderLayout.SOUTH);
            setContentPane(content);
            save.addActionListener(action -> submit());
            cancel.addActionListener(action -> dispose());
            getRootPane().setDefaultButton(save);
            setDefaultCloseOperation(DISPOSE_ON_CLOSE);
            pack();
            setMinimumSize(getSize());
            setLocationRelativeTo(owner);
        }

        private void addField(JPanel form, String labelText, JTextField input) {
            JLabel label = new JLabel(labelText);
            label.setLabelFor(input);
            form.add(label);
            form.add(input);
        }

        private void submit() {
            String idText = studentId.getText().strip();
            int id;
            try {
                id = Integer.parseInt(idText);
                if (id <= 0 || !idText.matches("[0-9]+")) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException invalidId) {
                showFeedback("Enter a valid TU student ID.", studentId);
                return;
            }
            String fullName = name.getText().strip();
            String address = email.getText().strip();
            String number = phone.getText().strip();
            if (fullName.isEmpty() || fullName.length() > 50) {
                showFeedback("Enter a name of up to 50 characters.", name);
                return;
            }
            if (address.length() > 50 || !address.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
                showFeedback("Enter a valid email of up to 50 characters.", email);
                return;
            }
            if (number.length() > 15 || !number.matches("[+()0-9 .-]*[0-9][+()0-9 .-]*")) {
                showFeedback("Enter a phone number of up to 15 characters.", phone);
                return;
            }
            save(new RegistrationForm(id, fullName, address, number));
        }

        private void save(RegistrationForm form) {
            setSaving(true);
            feedback.setText("Saving registration…");
            new SwingWorker<Database.Registration, Void>() {
                @Override protected Database.Registration doInBackground() throws SQLException {
                    return source.register(form, event.id());
                }

                @Override protected void done() {
                    setSaving(false);
                    try {
                        Database.Registration result = get();
                        if (result.status() == Database.RegistrationStatus.EMAIL_IN_USE) {
                            showFeedback("That email is already registered to another member.", email);
                            return;
                        }
                        boolean existing = result.status() == Database.RegistrationStatus.STUDENT_EXISTS;
                        updateRegisteredMember(new Member(form.studentId(), result.memberName()), existing);
                        dispose();
                        if (existing) {
                            loadAttendees("This student ID is already registered. Select the member and choose Check in.");
                            checkIn.requestFocusInWindow();
                        } else {
                            loadAttendees("Registration successful: " + result.memberName() + " is checked in.");
                        }
                    } catch (ExecutionException exception) {
                        System.err.println(exception.getCause());
                        showFeedback("Could not save registration. Check the event and try again.", null);
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                    }
                }
            }.execute();
        }

        private void setSaving(boolean saving) {
            save.setEnabled(!saving);
            cancel.setEnabled(!saving);
            studentId.setEditable(!saving);
            name.setEditable(!saving);
            email.setEditable(!saving);
            phone.setEditable(!saving);
            setDefaultCloseOperation(saving ? DO_NOTHING_ON_CLOSE : DISPOSE_ON_CLOSE);
        }

        private void showFeedback(String message, JTextField field) {
            feedback.setText(message);
            if (field != null) {
                field.requestFocusInWindow();
            }
        }
    }

    private void loadAttendees(String notice) {
        cancelAttendeeLoad();
        attendeeNames.clear();
        LasoEvent selected = (LasoEvent) events.getSelectedItem();
        if (selected == null) {
            return;
        }
        status.setText("Loading attendees…");
        attendeesTask = new SwingWorker<>() {
            @Override protected List<String> doInBackground() throws SQLException {
                return source.attendees(selected.id());
            }

            @Override protected void done() {
                if (this != attendeesTask || isCancelled()) {
                    return;
                }
                try {
                    List<String> names = get();
                    attendeeNames.addAll(names);
                    String count = "Attendees: " + names.size();
                    status.setText(notice.isEmpty() ? count : notice + " " + count);
                } catch (ExecutionException exception) {
                    String error = "Could not load attendees. Click Refresh to try again.";
                    showError(notice.isEmpty() ? error : notice + " " + error, exception);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        attendeesTask.execute();
    }

    private void cancelAttendeeLoad() {
        if (attendeesTask != null) {
            attendeesTask.cancel(true);
            attendeesTask = null;
        }
    }

    private void showError(String message, ExecutionException exception) {
        status.setText(message);
        System.err.println(exception.getCause());
    }

    public static void main(String[] args) {
        boolean demo = args.length == 1 && "--demo".equals(args[0]);
        if (args.length != 0 && !demo) {
            System.err.println("Usage: AttendanceApp [--demo]");
            return;
        }
        SwingUtilities.invokeLater(() -> new AttendanceApp(demo ? new DemoAttendance() : new MySqlAttendance(), demo));
    }
}
