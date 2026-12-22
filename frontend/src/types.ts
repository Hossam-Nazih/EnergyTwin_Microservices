export type AlertLevel = 'WARNING' | 'CRITICAL';
export type AlertStatus = 'OPEN' | 'ACKNOWLEDGED' | 'CLOSED';

export interface UserDto {
  id: string;
  username: string;
  email: string;
  roles: string[];
  enabled: boolean;
}

export interface TokenResponse {
  accessToken: string;
  refreshToken?: string | null;
  tokenType: string;
  expiresIn: number;
}

export interface BuildingDto {
  id: number;
  code: string;
  name: string;
  timezone: string;
  stepMinutes: number;
  unit: string;
}

export interface ObservationDto {
  id: number;
  buildingId: number;
  ts: string;
  value: number;
  imputed: boolean;
}

export interface ImportJobDto {
  jobId: string;
  buildingId: number;
  filename: string;
  status: 'PENDING' | 'RUNNING' | 'DONE' | 'FAILED';
  rowsTotal: number;
  rowsImported: number;
  rowsImputed: number;
  error?: string | null;
}

export interface QualityReportDto {
  buildingId: number;
  observations: number;
  imputed: number;
  imputedRatio: number;
  firstTs?: string | null;
  lastTs?: string | null;
}

export interface PredictionDto {
  id: string;
  buildingId: number;
  model: string;
  modelVersion: string;
  issuedAt: string;
  predictionFor: string;
  horizonMinutes: number;
  predictedValue: number;
  unit: string;
  intervalLow: number;
  intervalHigh: number;
  latencyMs?: number | null;
  alertRaised: boolean;
  actualValue?: number | null;
  absError?: number | null;
}

export interface ComparisonDto {
  buildingId: number;
  a: PredictionDto;
  b: PredictionDto;
  differenceAbs: number;
}

export interface ModelAccuracy {
  n: number;
  mae: number;
  coverage: number;
}

export interface AccuracyDto {
  buildingId: number;
  n: number;
  mae: number;
  rmse: number;
  coverage: number;
  byModel: Record<string, ModelAccuracy>;
}

export interface ThresholdDto {
  id: number;
  buildingId: string;
  name: string;
  value: number;
  unit: string;
  level: AlertLevel;
  active: boolean;
  createdBy: string;
  createdAt: string;
}

export interface ThresholdRequest {
  buildingId: string;
  name: string;
  value: number;
  unit: string;
  level: AlertLevel;
  active: boolean;
}

export interface AlertDto {
  id: number;
  thresholdId: number;
  buildingId: string;
  forecastId: string;
  predictedValue: number;
  thresholdValue: number;
  predictionFor: string;
  level: AlertLevel;
  status: AlertStatus;
  raisedAt: string;
  ackBy?: string | null;
  ackAt?: string | null;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

