import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

record LasoEvent(int id, String name, LocalDate date, String location, BigDecimal budget,
                 String description, String supplies, String eventType, String theme,
                 LocalTime startTime, LocalTime endTime, Integer expectedAttendance) {
    LasoEvent(int id, String name, LocalDate date, String location, BigDecimal budget,
              String description, String supplies) {
        this(id, name, date, location, budget, description, supplies, "", "", null, null, null);
    }

    LasoEvent withId(int newId) {
        return new LasoEvent(newId, name, date, location, budget, description, supplies,
                eventType, theme, startTime, endTime, expectedAttendance);
    }

    @Override public String toString() {
        return name + "  ·  " + date;
    }
}
