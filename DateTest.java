
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class DateTest {
    public static void main(String[] args) {
        String[] dates = {"8 févr. 2026 11:26 AM", "4 févr. 2026 5:45 PM"};
        String[] formats = {"d MMM yyyy h:mm a", "dd MMM yyyy h:mm a"};
        
        for(String date : dates) {
            boolean success = false;
            for(String format : formats) {
                try {
                    DateTimeFormatter formatter = DateTimeFormatter.ofPattern(format, Locale.FRENCH);
                    LocalDateTime dt = LocalDateTime.parse(date, formatter);
                    System.out.println("Success parsing: " + date + " -> " + dt.toString() + " with format " + format);
                    success = true;
                    break;
                } catch(Exception e) {
                    System.out.println("Failed format " + format + " on " + date + ": " + e.getMessage());
                }
            }
            if (!success) {
                System.out.println("Failed to parse " + date + " entirely.");
            }
        }
    }
}

