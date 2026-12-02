import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.List;
import java.util.ArrayList;

/**
 * Handles database operations for the encounter tracker.
 *
 * Provides methods for connecting to the SQLite database and creating,
 * retrieving, updating, and deleting combatants and their PF2e statistics.
 */
public class DatabaseManager {
    // JDBC URL used to connect to the SQLite database file.
    private static final String URL = "JDBC:sqlite:encounter_tracker.db";

    /**
     * Opens a database connection and enables foreign key enforcement
     * for that connection.
     *
     * @return an active database connection
     * @throws SQLException if a database connection cannot be established
     */
    public static Connection connect() throws SQLException {
        Connection connection = DriverManager.getConnection(URL);

        // SQLite foreign key enforcement must be enabled for each connection.
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON;");
        }
        return connection;
    }

    /**
     * Initializes the database by reading and executing the SQL commands
     * in schema.sql.
     */
    public static void initializeDatabase(){
        try(Connection connection = connect();
            // Load the schema file from the application's resources.
            InputStream input = DatabaseManager.class
                    .getResourceAsStream("resources/schema.sql")
        ){
            // Stop initialization if the schema file could not be found.
            if(input == null){
                IO.println("Could not find schema.sql");
                return;
            }

            // Read the schema file as UTF-8 text.
            String sql = new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8
            );

            // Execute each SQL command separately.
            try(Statement statement = connection.createStatement()){
                for(String command : sql.split(";")){
                    // Ignore empty commands, such as whitespace between statements.
                    if(!command.isBlank()){
                        statement.execute(command);
                    }
                }
            }

        }catch(SQLException | IOException e){
            // Print database or file-reading errors encountered during initialization.
            e.printStackTrace();
        }
    }

    /**
     * Inserts a combatant into the database.
     *
     * The generated database ID is stored on the combatant after insertion.
     *
     * @param combatant the combatant to insert
     * @return true if one row was inserted; otherwise false
     */
    public static boolean insertCombatant(Combatant combatant){
        String sql = "INSERT INTO combatants(name, max_hp, armor_class, category_id) " +
                "VALUES (?, ?, ?, ?);";
        try(Connection conn = DatabaseManager.connect();
            // Request the generated database key so it can be assigned to the combatant.
            PreparedStatement insertStmt = conn.prepareStatement(
                    sql, Statement.RETURN_GENERATED_KEYS
            )){
            // Bind the combatant's values to the insert statement.
            insertStmt.setString(1, combatant.getName());
            insertStmt.setInt(2, combatant.getMaxHP());
            insertStmt.setInt(3, combatant.getArmorClass());
            insertStmt.setInt(4, getCategoryId(combatant.getCategory()));

            int rowsAffected = insertStmt.executeUpdate();
            ResultSet keys = insertStmt.getGeneratedKeys();

            // Store the generated ID on the combatant when one is returned.
            if (keys.next()) {
                int generatedId = keys.getInt(1);
                combatant.setDatabaseId(generatedId);
                return rowsAffected == 1;
            }
            return false;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    // Should sanitize and trim the param before it gets here (and make case-insensitive)
    // searchBy should be a dropdown list of each column for the combatant, and joined columns

    /**
     * Searches for combatants using the selected search field.
     *
     * @param searchParam the text to search for
     * @param searchBy the field to search, such as Name or Category
     * @return a list of matching combatants
     */
    public static List<Combatant> searchCombatant(String searchParam, String searchBy){
        // Retrieve the combatant's category name along with its other database fields.
        StringBuilder sql = new StringBuilder("SELECT combatants.*, categories.name AS category_name FROM combatants " +
                "INNER JOIN categories ON combatants.category_id = categories.id");

        // Add wildcards so the search can match text within a field.
        searchParam = "%" + searchParam + "%";
        try(Connection conn = DatabaseManager.connect()){
            // Add the appropriate WHERE clause based on the selected search field.
            switch(searchBy){
                case "Name": sql.append(" WHERE combatants.name LIKE ?");
                    break;
                case "Category":
                    sql.append(" WHERE categories.name LIKE ?");
                    break;
                case "Creature Type":
                    // Join the creature-type relationship tables to search by creature type.
                    sql.append(" INNER " +
                            "JOIN combatant_creature_type ON " +
                            "combatants.id = combatant_creature_type.combatant_id " +
                            "INNER JOIN creature_type ON combatant_creature_type.creature_type_id " +
                            "= creature_type.id WHERE creature_type.name LIKE ?;");
                    break;
                default:
                    // Use a condition that matches all rows if no recognized field was selected.
                    sql.append(" WHERE 1=1");
                    break;
            }

            // Use a prepared statement to bind the search text.
            PreparedStatement selectStmt = conn.prepareStatement(String.valueOf(sql));
            selectStmt.setString(1, searchParam);
            ResultSet results = selectStmt.executeQuery();

            // Convert each matching database row into a Combatant object.
            List<Combatant> search = new ArrayList<>();
            while(results.next()){
                int id = results.getInt("id");
                String name = results.getString("name");
                int maxHP = results.getInt("max_hp");
                int armorClass = results.getInt("armor_class");
                String creatureCategory = results.getString("category_name");

                // Library combatants start with initiative 0 and current HP equal to max HP.
                Combatant newCom = new Combatant(name, 0, maxHP, maxHP, armorClass, creatureCategory);
                newCom.setDatabaseId(id);
                search.add(newCom);
            }
            return search;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Finds the database ID associated with a category name.
     *
     * @param categoryName the category name to look up
     * @return the category ID, or -1 if no matching category is found
     */
    public static int getCategoryId(String categoryName){
        int targetCategory = -1;
        String sql = "SELECT id FROM categories WHERE name = ?;";
        try(Connection conn = DatabaseManager.connect();
            PreparedStatement selectStmt = conn.prepareStatement(sql)){
            // Bind the category name to the lookup query.
            selectStmt.setString(1, categoryName);
            try(ResultSet results = selectStmt.executeQuery()){

                // Store the ID if a matching category exists.
                if (results.next()) {
                    targetCategory = results.getInt("id");
                }

            }
        }catch(SQLException e){
            e.printStackTrace();
        }
        return targetCategory;
    }

    /**
     * Updates the stored fields for an existing combatant.
     *
     * @param combatant the combatant containing the updated values
     * @return true if one row was updated; otherwise false
     */
    public static boolean updateCombatant(Combatant combatant){
        // A combatant without a database ID cannot be matched to an existing row.
        if(combatant.getDatabaseId() == null){
            return false;
        }
        int rowsAffected = -1;
        String sql = "UPDATE combatants SET name = ?, max_hp = ?, " +
                "armor_class = ?, category_id = ? WHERE id = ?";
        try(Connection conn = DatabaseManager.connect();
            PreparedStatement updateStmt = conn.prepareStatement(sql)){
            // Bind the updated combatant values.
            updateStmt.setString(1, combatant.getName());
            updateStmt.setInt(2, combatant.getMaxHP());
            updateStmt.setInt(3, combatant.getArmorClass());

            // Resolve the category name to its database ID before updating.
            int categoryId = getCategoryId(combatant.getCategory());
            if(categoryId == -1){
                return false;
            }else{
                updateStmt.setInt(4, categoryId);
            }

            // Use the combatant's database ID to identify the row to update.
            updateStmt.setInt(5, combatant.getDatabaseId());
            rowsAffected = updateStmt.executeUpdate();

        }catch(SQLException e){
            e.printStackTrace();
        }
        return rowsAffected == 1;
    }


    /**
     * Deletes a combatant from the database.
     *
     * @param combatant the combatant to delete
     * @return true if one row was deleted; otherwise false
     */
    public static boolean deleteCombatant(Combatant combatant){
        // A combatant without a database ID cannot be matched to a database row.
        if(combatant.getDatabaseId() == null){
            return false;
        }
        String sql = "DELETE FROM combatants WHERE id = ?";
        try(Connection conn = DatabaseManager.connect();
            PreparedStatement deleteStmt = conn.prepareStatement(sql)){
            // Identify the combatant row by its database ID.
            deleteStmt.setInt(1, combatant.getDatabaseId());
            int rowsAffected = deleteStmt.executeUpdate();
            return rowsAffected == 1;
        }catch(SQLException e){
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Retrieves every combatant stored in the database.
     *
     * @return a list containing the stored combatants
     */
    public static List<Combatant> getAllCombatants(){
        // Join categories so each combatant's category name is included in the results.
        StringBuilder sql = new StringBuilder("SELECT combatants.*, categories.name AS category_name FROM combatants " +
                "INNER JOIN categories ON combatants.category_id = categories.id");
        try(Connection conn = DatabaseManager.connect()){
            PreparedStatement selectStmt = conn.prepareStatement(String.valueOf(sql));
            ResultSet results = selectStmt.executeQuery();

            // Convert each database row into a Combatant object.
            List<Combatant> search = new ArrayList<>();
            while(results.next()){
                int id = results.getInt("id");
                String name = results.getString("name");
                int maxHP = results.getInt("max_hp");
                int armorClass = results.getInt("armor_class");
                String creatureCategory = results.getString("category_name");

                // Library combatants start with initiative 0 and current HP equal to max HP.
                Combatant newCom = new Combatant(name, 0, maxHP, maxHP, armorClass, creatureCategory);
                newCom.setDatabaseId(id);
                search.add(newCom);
            }
            return search;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Inserts a combatant's PF2e statistics into the database.
     *
     * @param combatant the combatant associated with the statistics
     * @param stat the PF2e statistics to store
     * @return true if one row was inserted; otherwise false
     */
    public static boolean insertStats(Combatant combatant, PF2eStatBlock stat){
        String sql = "INSERT INTO pf2e_stat_block(combatant_id, level, " +
                "perception, fortitude, reflex, will, speed) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?);";
        int rowsAffected = -1;
        try(Connection conn = DatabaseManager.connect();
            PreparedStatement insertStmt = conn.prepareStatement(sql)){
            // Link the stat block to its combatant and bind each statistic.
            insertStmt.setInt(1, combatant.getDatabaseId());
            insertStmt.setInt(2, stat.getLevel());
            insertStmt.setInt(3, stat.getPerception());
            insertStmt.setInt(4, stat.getFortitude());
            insertStmt.setInt(5, stat.getReflex());
            insertStmt.setInt(6, stat.getWill());
            insertStmt.setInt(7, stat.getSpeed());
            rowsAffected = insertStmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return rowsAffected == 1;
    }

    /**
     * Updates the stored PF2e statistics for a combatant.
     *
     * @param combatant the combatant associated with the statistics
     * @param stat the updated PF2e statistics
     * @return true if one row was updated; otherwise false
     */
    public static boolean updateStats(Combatant combatant, PF2eStatBlock stat){
        // A combatant without a database ID cannot be matched to a stat-block row.
        if(combatant.getDatabaseId() == null){
            return false;
        }
        int rowsAffected = -1;
        String sql = "UPDATE pf2e_stat_block SET level = ?, perception = ?, " +
                "fortitude = ?, reflex = ?, will = ?, speed = ? WHERE combatant_id = ?";
        try(Connection conn = DatabaseManager.connect();
            PreparedStatement updateStmt = conn.prepareStatement(sql)){
            // Bind the updated statistics.
            updateStmt.setInt(1, stat.getLevel());
            updateStmt.setInt(2, stat.getPerception());
            updateStmt.setInt(3, stat.getFortitude());
            updateStmt.setInt(4, stat.getReflex());
            updateStmt.setInt(5, stat.getWill());
            updateStmt.setInt(6, stat.getSpeed());

            // Use the combatant ID to identify its stat-block row.
            updateStmt.setInt(7, combatant.getDatabaseId());
            rowsAffected = updateStmt.executeUpdate();

        }catch(SQLException e){
            e.printStackTrace();
        }
        return rowsAffected == 1;
    }

    /**
     * Deletes the PF2e statistics associated with a combatant.
     *
     * @param combatant the combatant whose statistics should be deleted
     * @return true if the delete statement completed without an error; otherwise false
     */
    public static boolean deleteStats(Combatant combatant){
        // A combatant without a database ID cannot be matched to a stat-block row.
        if(combatant.getDatabaseId() == null){
            return false;
        }
        String sql = "DELETE FROM pf2e_stat_block WHERE combatant_id = ?";
        try(Connection conn = DatabaseManager.connect();
            PreparedStatement deleteStmt = conn.prepareStatement(sql)){
            // Identify the stat-block row through its combatant ID.
            deleteStmt.setInt(1, combatant.getDatabaseId());
            int rowsAffected = deleteStmt.executeUpdate();
            return rowsAffected >= 0;
        }catch(SQLException e){
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Retrieves the PF2e statistics associated with a combatant ID.
     *
     * @param combatantId the database ID of the combatant
     * @return the matching PF2e stat block, or null if no row is found
     */
    public static PF2eStatBlock getPF2eStats(int combatantId) {
        String sql = "SELECT * FROM pf2e_stat_block WHERE combatant_id = ? ";
        try(Connection conn = DatabaseManager.connect();
            PreparedStatement selectStmt = conn.prepareStatement(sql)){
            // Look up the stat block using the combatant's database ID.
            selectStmt.setInt(1, combatantId);
            ResultSet results = selectStmt.executeQuery();

            // Build and return a stat-block object from the matching row.
            if(results.next()){
                int level = results.getInt("level");
                int perception = results.getInt("perception");
                int fortitude = results.getInt("fortitude");
                int reflex = results.getInt("reflex");
                int will = results.getInt("will");
                int speed = results.getInt("speed");
                return new PF2eStatBlock(level, perception, fortitude, reflex, will, speed);
            }else{
                // Return null when the combatant has no stored PF2e statistics.
                return null;
            }
        }catch(SQLException e) {
            e.printStackTrace();
        }
        return null;
    }
}
