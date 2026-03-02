
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class DateTest2 {
    public static void main(String[] args) {
        String test = "4 02 2026 10:09 pm";
        String format = "d MM yyyy h:mm a";
        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern(format, Locale.US);
            LocalDateTime dt = LocalDateTime.parse(test, formatter);
            System.out.println("Success! " + dt.toString());
        } catch(Exception e) {
            e.printStackTrace();
        }
    }
}

