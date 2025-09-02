package com.litmus7.services;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.nio.file.*;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.litmus7.dao.InventoryDAO;
import com.litmus7.dto.Inventory;
import com.litmus7.util.DatabaseConnectionUtil;
import com.litmus7.constants.files;

public class InventoryService {

    private static final Logger logger = Logger.getLogger(InventoryService.class.getName());
    private final InventoryDAO dao = new InventoryDAO();

    public File[] getCsvFiles() {
        File inputDir = new File(files.INPUT_FOLDER);
        if (!inputDir.exists() || !inputDir.isDirectory()) {
            logger.warning("Input folder does not exist: " + files.INPUT_FOLDER);
            return null;
        }
        return inputDir.listFiles((dir, name) -> name.endsWith(".csv"));
    }

    public boolean processSingleFile(File csvFile) {
        Connection conn = null;
        boolean success = false;

        try {
            logger.info("Processing file: " + csvFile.getName());
            List<Inventory> items = parseFileToInventoryList(csvFile);

            if (items.isEmpty()) {
                logger.warning("File " + csvFile.getName() + " is empty. Moving to error folder.");
                moveFile(csvFile, files.ERROR_FOLDER);
                return false;
            }

            conn = DatabaseConnectionUtil.getConnection();
            conn.setAutoCommit(false);

            dao.insertBatch(items, conn);

            conn.commit();
            success = true;
            moveFile(csvFile, files.PROCESSED_FOLDER);
            logger.info("File " + csvFile.getName() + " processed successfully.");

        } catch (Exception e) {
            logger.log(Level.SEVERE, "Error processing file " + csvFile.getName(), e);
            try {
                if (conn != null) conn.rollback();
            } catch (SQLException ex) {
                logger.log(Level.SEVERE, "Failed to rollback transaction", ex);
            }
            moveFile(csvFile, files.ERROR_FOLDER);
        } finally {
            try {
                if (conn != null) conn.close();
            } catch (SQLException e) {
                logger.log(Level.WARNING, "Failed to close database connection", e);
            }
        }
        return success;
    }

    private List<Inventory> parseFileToInventoryList(File csvFile) throws IOException {
        List<Inventory> items = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new FileReader(csvFile))) {
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                if (firstLine) {
                    firstLine = false;
                    continue;
                }
                if (line.trim().isEmpty()) continue;

                String[] parts = line.split(",");
                if (parts.length != 4) {
                    throw new IOException("Invalid format in file: " + csvFile.getName());
                }

                int sku = Integer.parseInt(parts[0].replace("\"", "").trim());
                String productName = parts[1].replace("\"", "").trim();
                int quantity = Integer.parseInt(parts[2].replace("\"", "").trim());
                float price = Float.parseFloat(parts[3].replace("\"", "").trim());

                items.add(new Inventory(sku, productName, quantity, price));
            }
        }
        return items;
    }


    private void moveFile(File file, String targetFolder) {
        try {
            Path targetPath = Paths.get(targetFolder, file.getName());
            Files.createDirectories(targetPath.getParent());
            Files.move(file.toPath(), targetPath, StandardCopyOption.REPLACE_EXISTING);
            logger.info("Moved file " + file.getName() + " to " + targetFolder);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Failed to move file " + file.getName(), e);
        }
    }

}