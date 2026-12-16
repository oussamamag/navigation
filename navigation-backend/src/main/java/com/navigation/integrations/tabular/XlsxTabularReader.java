package com.navigation.integrations.tabular;

import com.navigation.common.exception.BadRequestException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/**
 * Excel (.xlsx) reader for the first sheet. The first non-blank row is the header; blank rows are
 * skipped. Date-formatted numeric cells (and formulas yielding dates) are rendered as ISO-8601 UTC
 * instants so they round-trip into timestamp columns; everything else uses the displayed text.
 */
@Component
public class XlsxTabularReader implements TabularReader {

  @Override
  public TabularFormat format() {
    return TabularFormat.XLSX;
  }

  @Override
  public TabularData read(byte[] content) {
    if (content == null || content.length == 0) {
      throw new BadRequestException("Workbook body is empty");
    }
    try (XSSFWorkbook wb = open(content)) {
      if (wb.getNumberOfSheets() == 0) {
        throw new BadRequestException("Workbook has no sheet");
      }
      Sheet sheet = wb.getSheetAt(0);
      DataFormatter formatter = new DataFormatter();
      FormulaEvaluator evaluator = wb.getCreationHelper().createFormulaEvaluator();
      List<List<String>> table = new ArrayList<>();
      for (Row row : sheet) {
        List<String> values = new ArrayList<>();
        int last = row.getLastCellNum();
        for (int c = 0; c < last; c++) {
          values.add(cellText(row.getCell(c), formatter, evaluator));
        }
        if (values.stream().anyMatch(v -> v != null && !v.isBlank())) {
          table.add(values);
        }
      }
      if (table.size() < 2) {
        throw new BadRequestException("Workbook must have a header row and at least one data row");
      }
      return TabularData.fromTable(table);
    } catch (IOException e) {
      throw new BadRequestException("Body is not a valid .xlsx workbook");
    }
  }

  private static XSSFWorkbook open(byte[] content) {
    try {
      return new XSSFWorkbook(new ByteArrayInputStream(content));
    } catch (IOException | RuntimeException e) {
      throw new BadRequestException("Body is not a valid .xlsx workbook");
    }
  }

  private static String cellText(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
    if (cell == null) {
      return null;
    }
    boolean numeric = cell.getCellType() == CellType.NUMERIC
        || (cell.getCellType() == CellType.FORMULA
            && cell.getCachedFormulaResultType() == CellType.NUMERIC);
    if (numeric && DateUtil.isCellDateFormatted(cell)) {
      return cell.getLocalDateTimeCellValue().toInstant(ZoneOffset.UTC).toString();
    }
    String text = formatter.formatCellValue(cell, evaluator);
    return text == null || text.isBlank() ? null : text.trim();
  }
}
