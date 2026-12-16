export type PredictionType = 'TRAFFIC' | 'DELAY_RISK';

/** Mandatory governance banner attached to every forecast response (SPEC §6.2). */
export interface AdvisoryNotice {
  advisory: boolean;
  humanValidationRequired: boolean;
  notice: string;
}

export interface ForecastPoint {
  label: string;
  value: number;
  sampleSize: number | null;
}

export interface ForecastRequest {
  horizonDays: number | null;
  lookbackDays: number | null;
  airlineCode: string | null;
  airportCode: string | null;
}

export interface TrafficForecast {
  runId: string;
  type: PredictionType;
  method: string;
  horizonDays: number;
  lookbackDays: number;
  airlineCode: string | null;
  airportCode: string | null;
  confidence: string;
  basis: string;
  historicalFlights: number;
  averagePerDay: number;
  daily: ForecastPoint[];
  advisory: AdvisoryNotice;
}

export interface DelayRiskForecast {
  runId: string;
  type: PredictionType;
  method: string;
  horizonDays: number;
  lookbackDays: number;
  airlineCode: string | null;
  airportCode: string | null;
  confidence: string;
  basis: string;
  historicalFlights: number;
  expectedDelayRatePct: number;
  expectedCancellationRatePct: number;
  combinedRiskPct: number;
  riskLevel: string;
  byTimeSlot: ForecastPoint[];
  advisory: AdvisoryNotice;
}

export interface PredictionRun {
  id: string;
  requestedAt: string;
  requestedBy: string;
  type: PredictionType;
  horizonDays: number;
  lookbackDays: number;
  airlineCode: string | null;
  airportCode: string | null;
  method: string;
  summary: string | null;
}
