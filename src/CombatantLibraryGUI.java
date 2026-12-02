import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/**
 * Displays and manages the combatants stored in the database.
 * Users can search the library, view a selected combatant's PF2e statistics,
 * and add, edit, or delete combatants.
 *
 * The library can also send a selected combatant to an encounter.
 */
public class CombatantLibraryGUI {
    // Reference to the encounter window that opened this library.
    private final EncounterGUI encounterGUI;

    // Search controls used to enter a search term and select a search category.
    private JTextField searchField;
    private JComboBox<String> searchByBox;

    // Table model stores the rows displayed in the combatant table.
    private final DefaultTableModel model;

    // Main window containing the library interface.
    private final JFrame frame;

    // Combatants currently represented by the table rows.
    private List<Combatant> currentResults;

    // Table used to display and select combatants.
    private final JTable combatantTable;

    // Labels used to display the selected combatant's PF2e statistics.
    private JLabel levelLabel;
    private JLabel perceptionLabel;
    private JLabel fortitudeLabel;
    private JLabel reflexLabel;
    private JLabel willLabel;
    private JLabel speedLabel;

    // Panel containing the PF2e statistic labels.
    private JPanel statsPanel;

    //JTable
    //Search Controls --> search bar and drop down for criteria (name/category/creature_type)
    //New/Edit/Delete buttons
    //Add to Encounter button

    /**
     * Creates and displays the combatant library window.
     * Loads the combatants from the database, creates the table,
     * and sets up the search, statistics, and action panels.
     *
     * @param encounterGUI the encounter window that opened the library
     */
    public CombatantLibraryGUI(EncounterGUI encounterGUI){
        this.encounterGUI = encounterGUI;
        frame = new JFrame("Combatant Library");
        frame.setSize(700, 450);
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        // Define the columns shown in the combatant table.
        String[] columns = {"Name", "Category", "Hit Points", "AC"};

        // Retrieve the initial list of combatants from the database.
        currentResults = DatabaseManager.getAllCombatants();

        // Prevent users from editing table cells directly.
        // Combatant information must be changed through the Edit dialog.
        model = new DefaultTableModel(columns, 0){
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        combatantTable = new JTable(model);
        JScrollPane scrollPane = new JScrollPane(combatantTable);

        // Add each database combatant as a row in the table.
        for(Combatant c : currentResults){
            Object[] row = {
                    c.getName(),
                    c.getCategory(),
                    c.getMaxHP(),
                    c.getArmorClass()
            };
            model.addRow(row);
        }

        // Update the statistics panel whenever the table selection changes.
        combatantTable.getSelectionModel().addListSelectionListener(event -> {
            // Ignore intermediate selection events while the selection is changing.
            if(!event.getValueIsAdjusting()){
                boolean selected = combatantTable.getSelectedRow() != -1;

                // Show the statistics panel only when a row is selected.
                statsPanel.setVisible(selected);

                if (selected){
                    displaySelectedStats();
                }

                // Refresh the panel's layout after changing its visibility.
                statsPanel.getParent().revalidate();
                statsPanel.getParent().repaint();
            }
        });

        // The center area places the table beside the statistics panel.
        JPanel centerPanel = new JPanel(new BorderLayout(10, 0));
        centerPanel.add(scrollPane, BorderLayout.CENTER);
        centerPanel.add(createStatsPanel(), BorderLayout.EAST);

        // Keep the statistics panel hidden until a combatant is selected.
        statsPanel.setVisible(false);

        // Add the search controls above the table and action buttons below it.
        frame.add(createSearchPanel(), BorderLayout.NORTH);
        frame.add(createActionPanel(), BorderLayout.SOUTH);
        frame.add(centerPanel, BorderLayout.CENTER);

        frame.setVisible(true);
    }

    /**
     * Displays the PF2e statistics for the currently selected combatant.
     *
     * If the combatant does not have a PF2e stat block, each label displays N/A.
     */
    public void displaySelectedStats() {
        int selectedRow = combatantTable.getSelectedRow();

        // There is no combatant to display if no row is selected.
        if (selectedRow == -1) {
            return;
        }

        // Convert the selected table row to the corresponding model row.
        int modelRow = combatantTable.convertRowIndexToModel(selectedRow);
        Combatant selectedCombatant = currentResults.get(modelRow);

        // Retrieve the selected combatant's optional PF2e statistics.
        PF2eStatBlock stats = DatabaseManager.getPF2eStats(selectedCombatant.getDatabaseId());

        if(stats == null){
            // Display N/A when no stat block is associated with this combatant.
            levelLabel.setText("Level: N/A");
            perceptionLabel.setText("Perception: N/A");
            fortitudeLabel.setText("Fortitude: N/A");
            reflexLabel.setText("Reflex: N/A");
            willLabel.setText("Will: N/A");
            speedLabel.setText("Speed: N/A");
        }else{
            // Display the values retrieved from the combatant's stat block.
            levelLabel.setText("Level: " + stats.getLevel());
            perceptionLabel.setText("Perception: +" + stats.getPerception());
            fortitudeLabel.setText("Fortitude: +" + stats.getFortitude());
            reflexLabel.setText("Reflex: +" + stats.getReflex());
            willLabel.setText("Will: +" + stats.getWill());
            speedLabel.setText("Speed: " + stats.getSpeed());
        }
    }

    /**
     * Creates the panel that displays PF2e statistics.
     *
     * @return the statistics panel
     */
    public JPanel createStatsPanel(){
        statsPanel = new JPanel();

        // Stack the statistic labels vertically.
        statsPanel.setLayout(new BoxLayout(statsPanel, BoxLayout.Y_AXIS));
        statsPanel.setPreferredSize(new Dimension(190, 300));
        statsPanel.setBorder(BorderFactory.createTitledBorder("PF2e Statistics"));

        // Create a label for each supported PF2e statistic.
        levelLabel = new JLabel("Level: ");
        perceptionLabel = new JLabel("Perception: ");
        fortitudeLabel = new JLabel("Fortitude: ");
        reflexLabel = new JLabel("Reflex: ");
        willLabel = new JLabel("Will: ");
        speedLabel = new JLabel("Speed: ");

        // Add the labels to the panel in display order.
        statsPanel.add(levelLabel);
        statsPanel.add(perceptionLabel);
        statsPanel.add(fortitudeLabel);
        statsPanel.add(reflexLabel);
        statsPanel.add(willLabel);
        statsPanel.add(speedLabel);

        return statsPanel;
    }

    /**
     * Creates the search panel.
     *
     * The user enters a search term, chooses a field to search by,
     * and presses Search to refresh the table with matching results.
     *
     * @return the search panel
     */
    public JPanel createSearchPanel(){
        JPanel searchPanel = new JPanel();

        searchField = new JTextField(30);

        // These are the available search categories.
        // Creature Type is not listed here, but will be implemented as a search param in the future. 
        String[] choices = {"Name", "Category"};
        searchByBox = new JComboBox<>(choices);

        JButton searchButton = new JButton("Search");

        // Search the database using the entered term and selected category.
        searchButton.addActionListener(e -> {
            String searchParam = searchField.getText();
            String searchBy = (String) searchByBox.getSelectedItem();

            List<Combatant> results = DatabaseManager.searchCombatant(searchParam, searchBy);

            // Replace the displayed rows with the search results.
            updateTable(results);
        });

        searchPanel.add(searchField);
        searchPanel.add(searchButton);
        searchPanel.add(searchByBox);

        return searchPanel;
    }

    //Creates pane at bottom of library for action buttons

    /**
     * Creates the panel containing the library's action buttons.
     * Each button opens the relevant dialog or adds the selected combatant
     * to the encounter.
     *
     * @return the action panel
     */
    public JPanel createActionPanel(){
        JPanel actionPanel = new JPanel();

        JButton deleteButton = new JButton("Delete");
        JButton addButton = new JButton("Add");
        JButton editButton = new JButton("Edit");
        JButton addToEncounterButton = new JButton("Add to Encounter");

        // Connect each button to its corresponding action.
        actionPanel.add(deleteButton);
        deleteButton.addActionListener(e -> showDeleteCombatantDialog());

        actionPanel.add(addButton);
        addButton.addActionListener(e -> showAddCombatantDialog());

        actionPanel.add(editButton);
        editButton.addActionListener(e -> showEditCombatantDialog());

        actionPanel.add(addToEncounterButton);
        addToEncounterButton.addActionListener(e -> addSelectedToEncounter());

        return actionPanel;
    }

    /**
     * Adds the selected library combatant to the open encounter.
     * The selected row is converted to a model row so the correct
     * combatant is retrieved even if the table has been sorted.
     */
    public void addSelectedToEncounter(){
        int selectedRow = combatantTable.getSelectedRow();

        // Do nothing if the user has not selected a combatant.
        if (selectedRow == -1) {
            return;
        }

        int modelRow = combatantTable.convertRowIndexToModel(selectedRow);

        // Pass the selected library combatant to the encounter window.
        encounterGUI.addExistingCombatant(currentResults.get(modelRow));
    }

    //The functionality of the delete button in the action pane

    /**
     * Displays a confirmation dialog and deletes the selected combatant.
     * The table is refreshed after a successful deletion.
     */
    public void showDeleteCombatantDialog(){
        int selectedRow = combatantTable.getSelectedRow();

        // Require a selection before attempting to delete.
        if(selectedRow == -1){
            JOptionPane.showMessageDialog(frame, "Please select a combatant to delete.");
            return;
        }

        int modelRow = combatantTable.convertRowIndexToModel(selectedRow);
        Combatant selectedCombatant = currentResults.get(modelRow);

        // Ask the user to confirm the deletion.
        JPanel inputPanel = new JPanel(new GridLayout(4, 2, 10, 10));
        inputPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        int result = JOptionPane.showConfirmDialog(
                frame,
                "Are you sure you want to delete " + selectedCombatant.getName() + "?",
                "Delete Combatant",
                JOptionPane.OK_CANCEL_OPTION
        );

        // Stop if the user cancels the confirmation dialog.
        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        // Delete the selected combatant from the database.
        boolean success = DatabaseManager.deleteCombatant(selectedCombatant);

        if (success) {
            // Reload the full library after a successful deletion.
            updateTable(DatabaseManager.getAllCombatants());
            JOptionPane.showMessageDialog(frame, "Combatant deleted successfully.");
        } else {
            JOptionPane.showMessageDialog(frame, "Failed to delete combatant.");
        }
    }


    //The functionality of the edit button in the action pane

    /**
     * Opens a dialog for editing the selected combatant.
     * The dialog allows the user to update basic combatant information
     * and add, update, or remove its optional PF2e stat block.
     */
    public void showEditCombatantDialog(){
        int selectedRow = combatantTable.getSelectedRow();

        // Require a selected combatant before opening the edit dialog.
        if(selectedRow == -1){
            JOptionPane.showMessageDialog(frame, "Please select a combatant to edit.");
            return;
        }

        int modelRow = combatantTable.convertRowIndexToModel(selectedRow);
        Combatant selectedCombatant = currentResults.get(modelRow);

        // Retrieve any existing PF2e statistics for this combatant.
        PF2eStatBlock selectedStats = DatabaseManager.getPF2eStats(selectedCombatant.getDatabaseId());

        // The dialog uses separate panels for basic information and PF2e stats.
        JPanel inputPanel = new JPanel(new GridLayout(1, 2, 10, 10));
        JPanel statsPanel = new JPanel(new GridLayout(6, 2, 10, 10));
        JPanel basicPanel = new JPanel(new GridLayout(5, 2, 10, 10));

        inputPanel.add(basicPanel);
        inputPanel.add(statsPanel);

        // Create the six PF2e statistic fields.
        JTextField[] statFields = addStats(statsPanel);

        // Populate the fields if the selected combatant already has a stat block.
        if(selectedStats != null){
            statFields[0].setText(String.valueOf(selectedStats.getLevel()));
            statFields[1].setText(String.valueOf(selectedStats.getPerception()));
            statFields[2].setText(String.valueOf(selectedStats.getFortitude()));
            statFields[3].setText(String.valueOf(selectedStats.getReflex()));
            statFields[4].setText(String.valueOf(selectedStats.getWill()));
            statFields[5].setText(String.valueOf(selectedStats.getSpeed()));
        }

        inputPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        // Create the basic combatant fields, pre-filled with current values.
        JLabel nameLabel = new JLabel("Name:");
        JTextField nameField = new JTextField(selectedCombatant.getName());

        JLabel maxHPLabel = new JLabel("Max HP:");
        JTextField maxHPField = new JTextField(String.valueOf(selectedCombatant.getMaxHP()));

        JLabel acLabel = new JLabel("Armor Class:");
        JTextField acField = new JTextField(String.valueOf(selectedCombatant.getArmorClass()));

        JLabel categoryLabel = new JLabel("Category:");
        String[] choices = {"Player", "NPC", "Monster"};
        JComboBox<String> categoryBox = new JComboBox<>(choices);

        // Set the category dropdown to the combatant's existing category.
        categoryBox.setSelectedItem(selectedCombatant.getCategory());

        // Add the basic fields to their panel.
        basicPanel.add(nameLabel);
        basicPanel.add(nameField);
        basicPanel.add(maxHPLabel);
        basicPanel.add(maxHPField);
        basicPanel.add(acLabel);
        basicPanel.add(acField);
        basicPanel.add(categoryLabel);
        basicPanel.add(categoryBox);

        // Display the edit dialog and stop if the user cancels.
        int result = JOptionPane.showConfirmDialog(
                frame,
                inputPanel,
                "Edit Combatant",
                JOptionPane.OK_CANCEL_OPTION
        );

        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        try {
            // Read and validate the basic combatant information.
            String name = nameField.getText().trim();

            if(name.isBlank()) {
                JOptionPane.showMessageDialog(frame, "Please enter a name.");
                return;
            }

            int maxHP = Integer.parseInt(maxHPField.getText().trim());
            int armorClass = Integer.parseInt(acField.getText().trim());
            String category = (String) categoryBox.getSelectedItem();

            // Determine whether the PF2e fields are all empty, all filled, or partially filled.
            boolean allEmpty = true;
            boolean anyEmpty = false;

            for (JTextField field : statFields) {
                if (field.getText().trim().isEmpty()) {
                    anyEmpty = true;
                } else {
                    allEmpty = false;
                }
            }

            // Require either all PF2e fields or none of them to be filled.
            if (anyEmpty && !allEmpty) {
                JOptionPane.showMessageDialog(
                        frame,
                        "Please fill in all stat fields, or leave them all empty."
                );
                return;
            }

            // Validate the minimum allowed values for HP and AC.
            if(maxHP < 1 || armorClass < 1){
                JOptionPane.showMessageDialog(frame, "Please enter Max HP of at least 1, and Armor Class of at least 1.");
                return;
            }

            // Update the selected combatant with the entered values.
            selectedCombatant.setMaxHP(maxHP);
            selectedCombatant.setArmorClass(armorClass);
            selectedCombatant.setCategory(category);
            selectedCombatant.setName(name);

            // Save the updated combatant information to the database.
            boolean success = DatabaseManager.updateCombatant(selectedCombatant);//NEED SOME TRY/CATCH FOR THIS AS WELL CURRENTLY NO CHECKING FOR IF THIS FAILS

            if (!success) {
                JOptionPane.showMessageDialog(frame, "Failed to update combatant.");
            }

            //Handle stat block changes

            // Track whether the stat block operation succeeds.
            boolean statsSuccess = true;

            if (allEmpty) {
                // If all stat fields are empty, remove an existing stat block if present.
                if (selectedStats != null) {
                    statsSuccess = DatabaseManager.deleteStats(selectedCombatant);
                }
            } else {
                // If fields are filled, create a new stat block from their values.
                PF2eStatBlock newStats = getNewStats(statFields);

                if (selectedStats != null) {
                    // Update the existing stat block.
                    statsSuccess = DatabaseManager.updateStats(selectedCombatant, newStats);
                } else {
                    // Insert a stat block if the combatant did not previously have one.
                    statsSuccess = DatabaseManager.insertStats(selectedCombatant, newStats);
                }
            }

            if(statsSuccess){
                // Refresh the table to show the latest combatant data.
                updateTable(DatabaseManager.getAllCombatants());
                JOptionPane.showMessageDialog(frame, "Combatant updated successfully");
            }else{
                JOptionPane.showMessageDialog(frame, "Combatant updated, but failed to update stat block.");
            }

        } catch (NumberFormatException ex) {
            // Show a helpful message if a numeric field contains invalid input.
            JOptionPane.showMessageDialog(
                    frame,
                    "Please enter valid numbers for all stat fields."
            );
        } catch (RuntimeException ex) {
            // Report runtime errors raised while interacting with the database.
            JOptionPane.showMessageDialog(
                    frame,
                    "A database error occurred: " + ex.getMessage()
            );
        }
    }

    /**
     * Reads the six PF2e statistic fields and creates a stat block.
     *
     * @param statFields text fields containing the PF2e statistic values
     * @return a PF2e stat block populated with the entered values
     */
    private static PF2eStatBlock getNewStats(JTextField[] statFields) {
        // Parse each text field into an integer.
        int level = Integer.parseInt(statFields[0].getText().trim());
        int perception = Integer.parseInt(statFields[1].getText().trim());
        int fortitude = Integer.parseInt(statFields[2].getText().trim());
        int reflex = Integer.parseInt(statFields[3].getText().trim());
        int will = Integer.parseInt(statFields[4].getText().trim());
        int speed = Integer.parseInt(statFields[5].getText().trim());

        // Construct the stat block using the entered values.
        PF2eStatBlock newStats = new PF2eStatBlock(
                level, perception, fortitude, reflex, will, speed);

        // Explicitly set each value on the new object.
        newStats.setLevel(level);
        newStats.setPerception(perception);
        newStats.setFortitude(fortitude);
        newStats.setReflex(reflex);
        newStats.setWill(will);
        newStats.setSpeed(speed);

        return newStats;
    }

    //The functionality of the add button in the action pane

    /**
     * Opens a dialog for creating a new library combatant.
     * The user can enter basic combatant information and optionally
     * provide a complete PF2e stat block.
     */
    public void showAddCombatantDialog(){
        // Create separate panels for basic information and PF2e statistics.
        JPanel inputPanel = new JPanel(new GridLayout(1, 2, 10, 10));
        JPanel statsPanel = new JPanel(new GridLayout(6, 2, 10, 10));
        JPanel basicPanel = new JPanel(new GridLayout(5, 2, 10, 10));

        inputPanel.add(basicPanel);
        inputPanel.add(statsPanel);

        // Create the PF2e statistic fields.
        JTextField[] statFields = addStats(statsPanel);

        // Hide the statistic fields unless the user enables them.
        statsPanel.setVisible(false);
        inputPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        // Create fields for the combatant's basic information.
        JLabel nameLabel = new JLabel("Name:");
        JTextField nameField = new JTextField();

        JLabel maxHPLabel = new JLabel("Max HP:");
        JTextField maxHPField = new JTextField();

        JLabel acLabel = new JLabel("Armor Class:");
        JTextField acField = new JTextField();

        JLabel categoryLabel = new JLabel("Category:");
        String[] choices = {"Player", "NPC", "Monster"};
        JComboBox<String> categoryBox = new JComboBox<>(choices);

        // Checkbox controls whether PF2e statistics are included.
        JCheckBox checkBox = new JCheckBox("Add Stats?");
        checkBox.setSelected(false);

        // Add the basic fields and checkbox to the panel.
        basicPanel.add(nameLabel);
        basicPanel.add(nameField);
        basicPanel.add(maxHPLabel);
        basicPanel.add(maxHPField);
        basicPanel.add(acLabel);
        basicPanel.add(acField);
        basicPanel.add(categoryLabel);
        basicPanel.add(categoryBox);
        basicPanel.add(checkBox);

        // Show or hide the PF2e fields when the checkbox changes.
        checkBox.addActionListener(e -> {
            statsPanel.setVisible(checkBox.isSelected());
            inputPanel.revalidate();
            inputPanel.repaint();
        });

        // Show the add dialog and stop if the user cancels.
        int result = JOptionPane.showConfirmDialog(
                frame,
                inputPanel,
                "New Combatant",
                JOptionPane.OK_CANCEL_OPTION
        );

        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        try {
            // Read and validate the combatant's name.
            String name = nameField.getText().trim();

            if(name.isBlank()) {
                JOptionPane.showMessageDialog(frame, "Please enter a name.");
                return;
            }

            int maxHP = Integer.parseInt(maxHPField.getText().trim());
            int armorClass = Integer.parseInt(acField.getText().trim());
            String category = (String) categoryBox.getSelectedItem();

            // Require positive values for maximum HP and armor class.
            if(maxHP < 1 || armorClass < 1){
                JOptionPane.showMessageDialog(frame, "Please enter Max HP of at least 1, and Armor Class of at least 1.");
                return;
            }

            // New library combatants start with initiative 0 and full HP.
            Combatant newCombatant = new Combatant(name, 0, maxHP, maxHP, armorClass, category);

            // Parse the optional stat block before inserting the combatant.
            PF2eStatBlock newStats = getNewStats(checkBox, statFields);

            // Insert the basic combatant record into the database.
            boolean inserted = DatabaseManager.insertCombatant(newCombatant);

            if (!inserted) {
                JOptionPane.showMessageDialog(frame, "Could not insert combatant.");
                return;
            }

            // Insert the optional PF2e stat block if one was provided.
            if(newStats != null) {
                DatabaseManager.insertStats(newCombatant, newStats);
            }

            // Refresh the table so the new combatant appears in the library.
            updateTable(DatabaseManager.getAllCombatants());

        } catch (NumberFormatException ex) {
            // Display an error if a numeric field contains invalid input.
            JOptionPane.showMessageDialog(
                    frame,
                    "Please enter valid numbers for all stat fields."
            );
        } catch (RuntimeException ex) {
            // Report database or other runtime errors.
            JOptionPane.showMessageDialog(
                    frame,
                    "A database error occurred: " + ex.getMessage()
            );
        }

    }

    /**
     * Reads the optional PF2e fields from the add dialog.
     *
     * @param checkBox indicates whether the user selected Add Stats
     * @param statFields text fields containing the statistic values
     * @return a populated stat block, or null if stats were not selected
     */
    private static PF2eStatBlock getNewStats(JCheckBox checkBox, JTextField[] statFields) {
        // No stat block is created when the checkbox is not selected.
        if(!checkBox.isSelected()) {
            return null;
        }

        // Parse the entered values into integers.
        int level = Integer.parseInt(statFields[0].getText().trim());
        int perception = Integer.parseInt(statFields[1].getText().trim());
        int fortitude = Integer.parseInt(statFields[2].getText().trim());
        int reflex = Integer.parseInt(statFields[3].getText().trim());
        int will = Integer.parseInt(statFields[4].getText().trim());
        int speed = Integer.parseInt(statFields[5].getText().trim());

        // Return a new stat block containing the entered values.
        return new PF2eStatBlock(level, perception, fortitude, reflex, will, speed);
    }


    /**
     * Creates the six PF2e statistic labels and input fields.
     *
     * @param statsPanel panel that will contain the labels and fields
     * @return an array of the text fields in statistic order
     */
    public JTextField[] addStats(JPanel statsPanel){
        // Create a label and text field for each supported statistic.
        JLabel levelLabel = new JLabel("Level:");
        JTextField levelField = new JTextField();

        JLabel perceptionLabel = new JLabel("Perception:");
        JTextField perceptionField = new JTextField();

        JLabel fortLabel = new JLabel("Fortitude:");
        JTextField fortField = new JTextField();

        JLabel refLabel = new JLabel("Reflex:");
        JTextField refField = new JTextField();

        JLabel willLabel = new JLabel("Will:");
        JTextField willField = new JTextField();

        JLabel speedLabel = new JLabel("Speed:");
        JTextField speedField = new JTextField();

        // Add each label and its corresponding input field to the panel.
        statsPanel.add(levelLabel);
        statsPanel.add(levelField);
        statsPanel.add(perceptionLabel);
        statsPanel.add(perceptionField);
        statsPanel.add(fortLabel);
        statsPanel.add(fortField);
        statsPanel.add(refLabel);
        statsPanel.add(refField);
        statsPanel.add(willLabel);
        statsPanel.add(willField);
        statsPanel.add(speedLabel);
        statsPanel.add(speedField);

        // Return the fields in the order expected by the stat parsing methods.
        return new JTextField[] {
                levelField,
                perceptionField,
                fortField,
                refField,
                willField,
                speedField
        };
    }

    //Helper update method to refresh library table

    /**
     * Replaces the table's current rows with the supplied combatants.
     *
     * Also updates currentResults so table selections map to the new data.
     *
     * @param combatants combatants to display
     */
    private void updateTable(List<Combatant> combatants) {
        // Keep the backing list synchronized with the displayed table.
        currentResults = combatants;

        // Remove all existing rows before adding the updated results.
        model.setRowCount(0);

        // Add one row for each combatant in the supplied list.
        for (Combatant c : combatants) {
            Object[] row = {
                    c.getName(),
                    c.getCategory(),
                    c.getMaxHP(),
                    c.getArmorClass()
            };

            model.addRow(row);
        }
    }

}
