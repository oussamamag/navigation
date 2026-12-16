export interface CategoryCount {
  label: string;
  count: number;
}

export interface StatisticsOverview {
  totalFlights: number;
  delayed: number;
  cancelled: number;
  delayRatePct: number;
  avgDelayMinutes: number;
  cancellationRatePct: number;
  distinctAirlines: number;
  byStatus: CategoryCount[];
  byAircraftType: CategoryCount[];
  byAirline: CategoryCount[];
  byHour: CategoryCount[];
  monthly: CategoryCount[];
  byOrigin: CategoryCount[];
  byDestination: CategoryCount[];
}
