package com.navigation.integrations.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.navigation.common.exception.BadRequestException;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.integrations.tabular.CsvTabularReader;
import com.navigation.integrations.tabular.TabularFormat;
import com.navigation.integrations.tabular.TabularReaders;
import com.navigation.integrations.tabular.XlsxTabularReader;
import com.navigation.integrations.web.IntegrationDtos.FlightImportRow;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The same flight row mapping must serve CSV and XLSX: column aliases, status parsing, and the
 * structural rule that a flight_number column is mandatory.
 */
class FlightImportParserTest {

  private final FlightImportParser parser = new FlightImportParser(
      new TabularReaders(List.of(new CsvTabularReader(), new XlsxTabularReader())));

  @Test
  void csvMapsAliasesAndStatus() {
    String csv = "flight_number,airline,aircraft_type,origin,destination,scheduled_departure,status\n"
        + "AF123,AF,A320,DAAG,LFPG,2026-07-14T08:00:00Z,delayed\n";

    List<FlightImportRow> rows = parser.parse(TabularFormat.CSV, csv.getBytes(StandardCharsets.UTF_8));

    assertThat(rows).hasSize(1);
    FlightImportRow row = rows.get(0);
    assertThat(row.flightNumber()).isEqualTo("AF123");
    assertThat(row.airlineCode()).isEqualTo("AF");
    assertThat(row.aircraftTypeCode()).isEqualTo("A320");
    assertThat(row.originCode()).isEqualTo("DAAG");
    assertThat(row.destinationCode()).isEqualTo("LFPG");
    assertThat(row.scheduledDeparture()).isEqualTo(Instant.parse("2026-07-14T08:00:00Z"));
    assertThat(row.status()).isEqualTo(FlightStatus.DELAYED);
  }

  @Test
  void badCellsBecomeNullsForRowLevelReporting() {
    String csv = "flight_number,scheduled_departure,status\nAF9,not-a-date,bogus\n";

    FlightImportRow row = parser.parse(TabularFormat.CSV, csv.getBytes(StandardCharsets.UTF_8))
        .get(0);

    assertThat(row.flightNumber()).isEqualTo("AF9");
    assertThat(row.scheduledDeparture()).isNull();
    assertThat(row.status()).isNull();
  }

  @Test
  void missingFlightNumberColumnIsRejected() {
    assertThatThrownBy(() -> parser.parse(TabularFormat.CSV,
        "airline,origin\nAF,DAAG\n".getBytes(StandardCharsets.UTF_8)))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("flight_number");
  }
}
