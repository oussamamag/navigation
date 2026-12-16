package com.navigation.integrations.tabular;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.navigation.common.exception.BadRequestException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Format-agnostic tabular parsing (CSV + XLSX) shared by every integration. Covers the happy paths,
 * header normalization, Excel date cells, and the structural / format / size rejections.
 */
class TabularReadersTest {

  private final TabularReaders readers =
      new TabularReaders(List.of(new CsvTabularReader(), new XlsxTabularReader()));

  private static byte[] workbook(LocalDateTime when) throws IOException {
    try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet("Vols");
      CellStyle dateStyle = wb.createCellStyle();
      dateStyle.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("yyyy-mm-dd hh:mm"));
      Row header = sheet.createRow(0);
      header.createCell(0).setCellValue("Flight Number");
      header.createCell(1).setCellValue("scheduled_departure");
      Row data = sheet.createRow(1);
      data.createCell(0).setCellValue("AF123");
      data.createCell(1).setCellValue(when);
      data.getCell(1).setCellStyle(dateStyle);
      sheet.createRow(2); // blank row: must be skipped
      wb.write(out);
      return out.toByteArray();
    }
  }

  @Test
  void csvHappyPathNormalizesHeadersAndBlankCells() {
    TabularData data = readers.read(TabularFormat.CSV,
        "Flight Number,airline\r\nAF123,\r\n\"AF,456\",\"AF \"\"X\"\"\"\r\n"
            .getBytes(StandardCharsets.UTF_8));

    assertThat(data.headers()).containsExactly("flight_number", "airline");
    assertThat(data.rows()).hasSize(2);
    assertThat(data.rows().get(0).get("flight_number")).isEqualTo("AF123");
    assertThat(data.rows().get(0).get("airline")).isNull();
    assertThat(data.rows().get(1).get("flight_number")).isEqualTo("AF,456");
    assertThat(data.rows().get(1).get("airline")).isEqualTo("AF \"X\"");
  }

  @Test
  void csvToleratesUtf8ByteOrderMark() {
    byte[] withBom = ("﻿flight_number\nAF1\n").getBytes(StandardCharsets.UTF_8);
    assertThat(readers.read(TabularFormat.CSV, withBom).headers())
        .containsExactly("flight_number");
  }

  @Test
  void csvWithoutDataRowIsRejected() {
    assertThatThrownBy(() -> readers.read(TabularFormat.CSV, "flight_number\n".getBytes()))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("at least one data row");
  }

  @Test
  void emptyCsvIsRejected() {
    assertThatThrownBy(() -> readers.read(TabularFormat.CSV, "  ".getBytes()))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("empty");
  }

  @Test
  void xlsxHappyPathReadsFirstSheetAndDatesAsInstants() throws IOException {
    TabularData data = readers.read(TabularFormat.XLSX,
        workbook(LocalDateTime.of(2026, 7, 14, 8, 0)));

    assertThat(data.headers()).containsExactly("flight_number", "scheduled_departure");
    assertThat(data.rows()).hasSize(1);
    assertThat(data.rows().get(0).get("flight_number")).isEqualTo("AF123");
    assertThat(data.rows().get(0).get("scheduled_departure"))
        .isEqualTo("2026-07-14T08:00:00Z");
  }

  @Test
  void xlsxGarbageBytesAreRejectedAsBadRequest() {
    assertThatThrownBy(() -> readers.read(TabularFormat.XLSX, "not a zip".getBytes()))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining(".xlsx");
  }

  @Test
  void payloadOverSizeLimitIsRejectedBeforeParsing() {
    byte[] huge = new byte[TabularReaders.MAX_BYTES + 1];
    assertThatThrownBy(() -> readers.read(TabularFormat.CSV, huge))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
            .isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
  }

  @Test
  void contentTypeResolvesIgnoringParameters() {
    assertThat(TabularFormat.fromMediaType("text/csv; charset=UTF-8")).isEqualTo(TabularFormat.CSV);
    assertThat(TabularFormat.fromMediaType(TabularFormat.XLSX.mediaType()))
        .isEqualTo(TabularFormat.XLSX);
  }

  @Test
  void unsupportedContentTypeIsRejected() {
    assertThatThrownBy(() -> TabularFormat.fromMediaType("application/pdf"))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> TabularFormat.fromParam("pdf"))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  void formatParamIsCaseInsensitive() {
    assertThat(TabularFormat.fromParam("XlSx")).isEqualTo(TabularFormat.XLSX);
  }
}
