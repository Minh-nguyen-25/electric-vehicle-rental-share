import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

public class ClearDb {
    public static void main(String[] args) {
        try {
            Connection conn = DriverManager.getConnection("jdbc:postgresql://localhost:5432/ev_rent_db", "postgres", "20050810");
            Statement stmt = conn.createStatement();
            stmt.executeUpdate("DELETE FROM user_providers WHERE provider = 'facebook'");
            stmt.executeUpdate("DELETE FROM profiles WHERE email LIKE '%\\u0040%'");
            System.out.println("Cleaned up fake profiles and links successfully!");
            conn.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
