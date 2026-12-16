export type FlightStatus =
  | 'SCHEDULED'
  | 'BOARDING'
  | 'DEPARTED'
  | 'EN_ROUTE'
  | 'LANDED'
  | 'DELAYED'
  | 'CANCELLED'
  | 'DIVERTED';

export const FLIGHT_STATUSES: FlightStatus[] = [
  'SCHEDULED',
  'BOARDING',
  'DEPARTED',
  'EN_ROUTE',
  'LANDED',
  'DELAYED',
  'CANCELLED',
  'DIVERTED',
];

export interface Flight {
  id: string;
  flightNumber: string;
  airlineCode: string;
  airlineName: string;
  aircraftTypeCode: string;
  originCode: string;
  destinationCode: string;
  scheduledDeparture: string | null;
  scheduledArrival: string | null;
  actualDeparture: string | null;
  actualArrival: string | null;
  runway: string | null;
  status: FlightStatus;
}

export interface FlightEvent {
  id: string;
  eventType: string;
  description: string | null;
  occurredAt: string;
  recordedBy: string | null;
}

export interface FlightDetail {
  flight: Flight;
  remarks: string | null;
  events: FlightEvent[];
}

export interface FlightPage {
  content: Flight[];
  total: number;
  page: number;
  size: number;
}

export interface Reference {
  code: string;
  name: string;
}

export interface FlightPayload {
  flightNumber: string;
  airlineCode: string;
  aircraftTypeCode: string;
  originCode: string;
  destinationCode: string;
  scheduledDeparture: string | null;
  scheduledArrival: string | null;
  actualDeparture: string | null;
  actualArrival: string | null;
  runway: string | null;
  status: FlightStatus;
  remarks: string | null;
}

export interface FlightFilters {
  flightNumber?: string;
  status?: FlightStatus | '';
  airlineCode?: string;
}
