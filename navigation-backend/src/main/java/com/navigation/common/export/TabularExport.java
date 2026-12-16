package com.navigation.common.export;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.UnitValue;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Flat tabular rendering shared by every export endpoint (flights, apron report, statistics):
 * the same rows the CSV export already prints, just rendered as PDF/XLSX instead of text.
 */
public final class TabularExport {

  private TabularExport() {}

  /** One table within the export; {@code heading} may be null for a single-table export. */
  public record Section(String heading, List<String> headers, List<List<String>> rows) {}

  public static byte[] toPdf(String title, List<String> headers, List<List<String>> rows) {
    return toPdf(title, List.of(new Section(null, headers, rows)));
  }

  public static byte[] toPdf(String title, List<Section> sections) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    PdfDocument pdf = new PdfDocument(new PdfWriter(out));
    try (Document doc = new Document(pdf)) {
      doc.add(new Paragraph(title).setBold().setFontSize(16));
      for (Section section : sections) {
        if (section.heading() != null) {
          doc.add(new Paragraph(section.heading()).setBold().setFontSize(12).setMarginTop(12));
        }
        Table table = new Table(UnitValue.createPercentArray(section.headers().size()))
            .useAllAvailableWidth();
        section.headers().forEach(h -> table.addHeaderCell(new Cell().add(new Paragraph(h).setBold())));
        for (List<String> row : section.rows()) {
          for (String cell : row) {
            table.addCell(new Cell().add(new Paragraph(cell == null ? "" : cell)));
          }
        }
        doc.add(table);
      }
    }
    return out.toByteArray();
  }

  public static byte[] toExcel(String title, List<String> headers, List<List<String>> rows) {
    return toExcel(title, List.of(new Section(null, headers, rows)));
  }

  public static byte[] toExcel(String title, List<Section> sections) {
    try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet(sheetName(title));
      int r = 0;
      for (Section section : sections) {
        if (section.heading() != null) {
          sheet.createRow(r++).createCell(0).setCellValue(section.heading());
        }
        Row headerRow = sheet.createRow(r++);
        for (int c = 0; c < section.headers().size(); c++) {
          headerRow.createCell(c).setCellValue(section.headers().get(c));
        }
        for (List<String> row : section.rows()) {
          Row xlRow = sheet.createRow(r++);
          for (int c = 0; c < row.size(); c++) {
            xlRow.createCell(c).setCellValue(row.get(c) == null ? "" : row.get(c));
          }
        }
        r++;
      }
      wb.write(out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String sheetName(String title) {
    String name = title == null ? "Export" : title;
    return name.length() > 31 ? name.substring(0, 31) : name;
  }
}
