import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import javax.swing.text.JTextComponent;

final class EventEditor extends JDialog {
    @FunctionalInterface
    interface Saver {
        LasoEvent save(LasoEvent event) throws SQLException;
    }

    private final JComboBox<LasoEvent> eventPicker;
    private final JButton newEvent = new JButton("New event");
    private final JTextField name = new JTextField(28);
    private final JTextField date = new JTextField(28);
    private final JTextField location = new JTextField(28);
    private final JTextField budget = new JTextField(28);
    private final JTextArea description = new JTextArea(3, 28);
    private final JTextArea supplies = new JTextArea(3, 28);
    private final JLabel feedback = new JLabel(" ");
    private final JButton cancel = new JButton("Cancel");
    private final JButton save = new JButton("Save & open attendance");
    private final Saver saver;
    private LasoEvent savedEvent;

    EventEditor(JFrame owner, List<LasoEvent> events, LasoEvent selected, Saver saver) {
        super(owner, "Manage Events", true);
        this.saver = saver;
        eventPicker = new JComboBox<>(events.toArray(LasoEvent[]::new));
        eventPicker.setSelectedItem(selected);
        JLabel pickerLabel = new JLabel("Edit event");
        pickerLabel.setLabelFor(eventPicker);
        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.add(pickerLabel, BorderLayout.WEST);
        header.add(eventPicker, BorderLayout.CENTER);
        header.add(newEvent, BorderLayout.EAST);

        JPanel form = new JPanel(new GridBagLayout());
        addField(form, 0, "Event name", name, name);
        addField(form, 1, "Date (YYYY-MM-DD)", date, date);
        addField(form, 2, "Location", location, location);
        addField(form, 3, "Budget (USD)", budget, budget);
        addField(form, 4, "Description (optional)", description, scrollPane(description));
        addField(form, 5, "Supplies (optional)", supplies, scrollPane(supplies));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
        buttons.add(cancel);
        buttons.add(save);
        JPanel footer = new JPanel(new BorderLayout(0, 6));
        footer.add(feedback, BorderLayout.NORTH);
        footer.add(buttons, BorderLayout.SOUTH);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        content.add(header, BorderLayout.NORTH);
        content.add(form, BorderLayout.CENTER);
        content.add(footer, BorderLayout.SOUTH);
        setContentPane(content);

        eventPicker.addActionListener(action -> populate((LasoEvent) eventPicker.getSelectedItem()));
        newEvent.addActionListener(action -> {
            eventPicker.setSelectedItem(null);
            populate(null);
            name.requestFocusInWindow();
        });
        cancel.addActionListener(action -> dispose());
        save.addActionListener(action -> submit());
        populate(selected);
        getRootPane().setDefaultButton(save);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(owner);
    }

    LasoEvent savedEvent() {
        return savedEvent;
    }

    private void populate(LasoEvent event) {
        feedback.setText(event == null ? "Creating a new event" : " ");
        name.setText(event == null ? "" : event.name());
        date.setText(event == null ? "" : event.date().toString());
        location.setText(event == null ? "" : event.location());
        budget.setText(event == null ? "0.00" : event.budget().toPlainString());
        description.setText(event == null ? "" : event.description());
        supplies.setText(event == null ? "" : event.supplies());
    }

    private static JScrollPane scrollPane(JTextArea input) {
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        return new JScrollPane(input);
    }

    private static void addField(JPanel panel, int row, String text, JTextComponent input, JComponent field) {
        JLabel label = new JLabel(text);
        label.setLabelFor(input);
        panel.add(label, new GridBagConstraints(0, row, 1, 1, 0, 0,
                GridBagConstraints.NORTHWEST, GridBagConstraints.NONE, new Insets(4, 0, 4, 10), 0, 0));
        boolean multiline = field instanceof JScrollPane;
        panel.add(field, new GridBagConstraints(1, row, 1, 1, 1, multiline ? 1 : 0,
                GridBagConstraints.WEST, multiline ? GridBagConstraints.BOTH : GridBagConstraints.HORIZONTAL,
                new Insets(4, 0, 4, 0), 0, 0));
    }

    private void submit() {
        String eventName = name.getText().strip();
        String eventLocation = location.getText().strip();
        if (eventName.isEmpty() || eventName.length() > 50) {
            showFeedback("Enter an event name of up to 50 characters.", name);
            return;
        }
        LocalDate eventDate;
        try {
            eventDate = LocalDate.parse(date.getText().strip());
        } catch (DateTimeParseException invalidDate) {
            showFeedback("Enter a valid date in YYYY-MM-DD format.", date);
            return;
        }
        if (eventDate.getYear() < 1000 || eventDate.getYear() > 9999) {
            showFeedback("Enter a year from 1000 to 9999.", date);
            return;
        }
        if (eventLocation.isEmpty() || eventLocation.length() > 100) {
            showFeedback("Enter a location of up to 100 characters.", location);
            return;
        }
        String amount = budget.getText().strip();
        if (!amount.matches("[0-9]{1,8}(\\.[0-9]{1,2})?")) {
            showFeedback("Enter a budget from 0.00 to 99999999.99.", budget);
            return;
        }
        LasoEvent selected = (LasoEvent) eventPicker.getSelectedItem();
        saveEvent(new LasoEvent(selected == null ? 0 : selected.id(), eventName, eventDate, eventLocation,
                new BigDecimal(amount).setScale(2), description.getText().strip(), supplies.getText().strip()));
    }

    private void saveEvent(LasoEvent draft) {
        setSaving(true);
        feedback.setText("Saving event…");
        new SwingWorker<LasoEvent, Void>() {
            @Override protected LasoEvent doInBackground() throws SQLException {
                return saver.save(draft);
            }

            @Override protected void done() {
                try {
                    savedEvent = get();
                    dispose();
                } catch (ExecutionException failure) {
                    System.err.println(failure.getCause());
                    showFeedback("Could not save the event. Check the details and try again.", null);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } finally {
                    setSaving(false);
                }
            }
        }.execute();
    }

    private void setSaving(boolean saving) {
        for (var control : List.of(eventPicker, newEvent, save, cancel)) {
            control.setEnabled(!saving);
        }
        for (var field : List.of(name, date, location, budget, description, supplies)) {
            field.setEditable(!saving);
        }
        setDefaultCloseOperation(saving ? DO_NOTHING_ON_CLOSE : DISPOSE_ON_CLOSE);
    }

    private void showFeedback(String message, JTextComponent field) {
        feedback.setText(message);
        if (field != null) {
            field.requestFocusInWindow();
        }
    }
}
