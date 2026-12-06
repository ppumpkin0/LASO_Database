import java.math.BigDecimal;
import java.time.LocalDate;

record LasoEvent(int id, String name, LocalDate date, String location, BigDecimal budget,
                 String description, String supplies) {
    LasoEvent withId(int newId) {
        return new LasoEvent(newId, name, date, location, budget, description, supplies);
    }

    @Override public String toString() {
        return name + "  ·  " + date;
    }
}
