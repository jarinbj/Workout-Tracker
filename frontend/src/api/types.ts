export type EquipmentType =
  | 'MACHINE'
  | 'DUMBBELL'
  | 'BARBELL'
  | 'CARDIO'
  | 'BODYWEIGHT';

export type SessionStatus = 'IN_PROGRESS' | 'COMPLETED' | 'ABANDONED';

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  errors?: Record<string, string>;
}

export interface UserResponse {
  id: number;
  name: string;
  createdAt: string;
}

export interface CreateUserRequest {
  name: string;
}

export interface UpdateUserRequest {
  name: string;
}

export interface WorkoutDayResponse {
  id: number;
  name: string;
  rotationOrder: number;
  isActive: boolean;
}

export interface ActiveSessionSummaryResponse {
  id: number;
  startedAt: string;
  notes: string | null;
}

export interface LastSessionSetResponse {
  setNumber: number;
  weightLbs: number | null;
  reps: number | null;
  durationSeconds: number | null;
}

export interface ExerciseLastSessionResponse {
  id: number;
  name: string;
  muscleGroup: string;
  equipmentType: EquipmentType;
  defaultNotes: string | null;
  lastSessionId: number | null;
  lastPerformedAt: string | null;
  sets: LastSessionSetResponse[];
}

export interface NextRotationResponse {
  activeSession: ActiveSessionSummaryResponse | null;
  workoutDay: WorkoutDayResponse;
  exercises: ExerciseLastSessionResponse[];
}

export interface WorkoutDayLastSessionResponse {
  workoutDay: WorkoutDayResponse;
  exercises: ExerciseLastSessionResponse[];
}

export interface StartSessionRequest {
  workoutDayId: number;
  notes?: string | null;
}

export interface SessionResponse {
  id: number;
  workoutDayId: number;
  status: SessionStatus;
  startedAt: string;
  completedAt: string | null;
  notes: string | null;
}

export interface SessionSetDetailResponse {
  id: number;
  exerciseId: number;
  exerciseName: string;
  muscleGroup: string;
  equipmentType: EquipmentType;
  setNumber: number;
  weightLbs: number | null;
  reps: number | null;
  durationSeconds: number | null;
  loggedAt: string;
}

export interface SessionDetailResponse {
  id: number;
  workoutDayId: number;
  workoutDayName: string;
  status: SessionStatus;
  startedAt: string;
  completedAt: string | null;
  notes: string | null;
  sets: SessionSetDetailResponse[];
}

export interface LogSetRequest {
  exerciseId: number;
  setNumber?: number | null;
  weightLbs?: number | null;
  reps?: number | null;
  durationSeconds?: number | null;
}

export interface ExerciseSetResponse {
  id: number;
  sessionId: number;
  exerciseId: number;
  setNumber: number;
  weightLbs: number | null;
  reps: number | null;
  durationSeconds: number | null;
  loggedAt: string;
  isPersonalRecord: boolean;
  estimated1Rm: number | null;
}

export interface CompleteSessionRequest {
  notes?: string | null;
}

export interface AbandonSessionRequest {
  notes?: string | null;
}

export interface SessionSummaryResponse {
  id: number;
  workoutDayId: number;
  status: SessionStatus;
  startedAt: string;
  completedAt: string;
  notes: string | null;
  durationSeconds: number;
  durationFormatted: string;
  totalSets: number;
  totalVolume: number;
}

export interface ExerciseCatalogItemResponse {
  id: number;
  workoutDayId: number;
  workoutDayName: string;
  workoutDayIsActive: boolean;
  name: string;
  muscleGroup: string;
  equipmentType: EquipmentType;
  defaultNotes: string | null;
  isActive: boolean;
}

export interface CreateWorkoutDayRequest {
  name: string;
  rotationOrder: number;
}

export interface UpdateWorkoutDayRequest {
  name?: string;
  rotationOrder?: number;
  isActive?: boolean;
}

export interface CreateExerciseRequest {
  workoutDayId: number;
  name: string;
  muscleGroup: string;
  equipmentType: EquipmentType;
  defaultNotes?: string | null;
}

export interface UpdateExerciseRequest {
  workoutDayId?: number;
  name?: string;
  muscleGroup?: string;
  equipmentType?: EquipmentType;
  /** Omit to preserve existing notes; send empty string `""` to clear to NULL. */
  defaultNotes?: string;
  isActive?: boolean;
}

export interface ExerciseResponse {
  id: number;
  workoutDayId: number;
  name: string;
  muscleGroup: string;
  equipmentType: EquipmentType;
  defaultNotes: string | null;
  isActive: boolean;
}

export interface ExerciseHistoryEntryResponse {
  sessionId: number;
  completedAt: string;
  workoutDayName: string;
  setCount: number;
  topWeightLbs: number | null;
  totalVolumeLbs: number;
  topWeightDeltaLbs: number | null;
  volumeDeltaLbs: number | null;
  topDurationSeconds: number | null;
  totalDurationSeconds: number | null;
  topDurationDeltaSeconds: number | null;
}

export interface ExerciseHistoryResponse {
  exerciseId: number;
  name: string;
  muscleGroup: string;
  equipmentType: EquipmentType;
  defaultNotes: string | null;
  history: ExerciseHistoryEntryResponse[];
}

export interface MuscleGroupVolumeResponse {
  muscleGroup: string;
  totalSets: number;
  totalVolumeLbs: number;
}

export interface WeeklyVolumeResponse {
  weekStart: string;
  windowStart: string;
  windowEnd: string;
  timeZone: string;
  minSets: number;
  muscleGroups: MuscleGroupVolumeResponse[];
}
