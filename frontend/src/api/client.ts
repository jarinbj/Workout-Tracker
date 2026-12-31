import type {
  AbandonSessionRequest,
  CompleteSessionRequest,
  CreateExerciseRequest,
  CreateUserRequest,
  CreateWorkoutDayRequest,
  ExerciseCatalogItemResponse,
  ExerciseHistoryResponse,
  ExerciseResponse,
  ExerciseSetResponse,
  LogSetRequest,
  NextRotationResponse,
  ProblemDetail,
  SessionDetailResponse,
  SessionResponse,
  SessionSummaryResponse,
  StartSessionRequest,
  UpdateExerciseRequest,
  UpdateUserRequest,
  UpdateWorkoutDayRequest,
  UserResponse,
  WeeklyVolumeResponse,
  WorkoutDayLastSessionResponse,
  WorkoutDayResponse,
} from './types';

let activeUserId: number | null = null;

export function setActiveUserId(userId: number | null): void {
  activeUserId = userId;
}

function isUserScopedPath(path: string): boolean {
  if (path === '/api/v1/health' || path.startsWith('/api/v1/health?')) {
    return false;
  }
  if (
    path === '/api/v1/users' ||
    path.startsWith('/api/v1/users/') ||
    path.startsWith('/api/v1/users?')
  ) {
    return false;
  }
  return path.startsWith('/api/v1/');
}

export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly detail: string;
  readonly errors?: Record<string, string>;

  constructor(
    status: number,
    title: string,
    detail: string,
    errors?: Record<string, string>,
  ) {
    super(detail || title || `Request failed with status ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.title = title;
    this.detail = detail;
    this.errors = errors;
  }
}

async function parseError(response: Response): Promise<ApiError> {
  const contentType = response.headers.get('content-type') ?? '';
  if (
    contentType.includes('application/problem+json') ||
    contentType.includes('application/json')
  ) {
    try {
      const problem = (await response.json()) as ProblemDetail;
      const status = problem.status ?? response.status;
      const title = problem.title ?? (response.statusText || 'Request Error');
      const detail = problem.detail ?? title;
      return new ApiError(status, title, detail, problem.errors);
    } catch {
      // Fallback to generic HTTP error below
    }
  }

  return new ApiError(
    response.status,
    response.statusText || 'Request Error',
    `Request failed (${response.status})`,
  );
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const userHeaders: Record<string, string> = {};
  if (isUserScopedPath(path)) {
    if (activeUserId === null) {
      throw new ApiError(
        400,
        'Profile Required',
        'Select or create a profile before loading workout data.',
      );
    }
    userHeaders['X-User-Id'] = String(activeUserId);
  }

  let response: Response;
  try {
    response = await fetch(path, {
      ...init,
      headers: {
        Accept: 'application/json, application/problem+json',
        ...(init?.body !== undefined
          ? { 'Content-Type': 'application/json' }
          : {}),
        ...userHeaders,
        ...init?.headers,
      },
    });
  } catch {
    throw new ApiError(
      0,
      'Network Error',
      'Unable to reach the workout API. Check your connection and try again.',
    );
  }

  if (!response.ok) {
    throw await parseError(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (await response.json()) as T;
}

export const api = {
  listUsers(): Promise<UserResponse[]> {
    return request<UserResponse[]>('/api/v1/users');
  },

  createUser(payload: CreateUserRequest): Promise<UserResponse> {
    return request<UserResponse>('/api/v1/users', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  updateUser(
    userId: number,
    payload: UpdateUserRequest,
  ): Promise<UserResponse> {
    return request<UserResponse>(`/api/v1/users/${userId}`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    });
  },

  getNextRotation(): Promise<NextRotationResponse> {
    return request<NextRotationResponse>('/api/v1/rotation/next');
  },

  getWorkoutDays(options?: {
    includeArchived?: boolean;
  }): Promise<WorkoutDayResponse[]> {
    const path = options?.includeArchived
      ? '/api/v1/workout-days?includeArchived=true'
      : '/api/v1/workout-days';
    return request<WorkoutDayResponse[]>(path);
  },

  createWorkoutDay(
    payload: CreateWorkoutDayRequest,
  ): Promise<WorkoutDayResponse> {
    return request<WorkoutDayResponse>('/api/v1/workout-days', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  updateWorkoutDay(
    workoutDayId: number,
    payload: UpdateWorkoutDayRequest,
  ): Promise<WorkoutDayResponse> {
    return request<WorkoutDayResponse>(`/api/v1/workout-days/${workoutDayId}`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    });
  },

  getWorkoutDayLastSession(
    workoutDayId: number,
  ): Promise<WorkoutDayLastSessionResponse> {
    return request<WorkoutDayLastSessionResponse>(
      `/api/v1/workout-days/${workoutDayId}/last-session`,
    );
  },

  listExercises(options?: {
    includeArchived?: boolean;
  }): Promise<ExerciseCatalogItemResponse[]> {
    const path = options?.includeArchived
      ? '/api/v1/exercises?includeArchived=true'
      : '/api/v1/exercises';
    return request<ExerciseCatalogItemResponse[]>(path);
  },

  createExercise(payload: CreateExerciseRequest): Promise<ExerciseResponse> {
    return request<ExerciseResponse>('/api/v1/exercises', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  updateExercise(
    exerciseId: number,
    payload: UpdateExerciseRequest,
  ): Promise<ExerciseResponse> {
    return request<ExerciseResponse>(`/api/v1/exercises/${exerciseId}`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    });
  },

  getExerciseHistory(exerciseId: number): Promise<ExerciseHistoryResponse> {
    return request<ExerciseHistoryResponse>(
      `/api/v1/exercises/${exerciseId}/history`,
    );
  },

  getWeeklyVolume(params?: {
    weekStart?: string;
    minSets?: number;
    timeZone?: string;
  }): Promise<WeeklyVolumeResponse> {
    const search = new URLSearchParams();
    if (params?.weekStart) {
      search.set('weekStart', params.weekStart);
    }
    if (params?.minSets !== undefined) {
      search.set('minSets', String(params.minSets));
    }
    if (params?.timeZone) {
      search.set('timeZone', params.timeZone);
    }
    const qs = search.toString();
    return request<WeeklyVolumeResponse>(
      qs ? `/api/v1/stats/weekly-volume?${qs}` : '/api/v1/stats/weekly-volume',
    );
  },

  startSession(payload: StartSessionRequest): Promise<SessionResponse> {
    return request<SessionResponse>('/api/v1/sessions', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  getSessionDetail(sessionId: number): Promise<SessionDetailResponse> {
    return request<SessionDetailResponse>(`/api/v1/sessions/${sessionId}`);
  },

  logSet(
    sessionId: number,
    payload: LogSetRequest,
  ): Promise<ExerciseSetResponse> {
    return request<ExerciseSetResponse>(`/api/v1/sessions/${sessionId}/sets`, {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  deleteSet(sessionId: number, setId: number): Promise<void> {
    return request<void>(`/api/v1/sessions/${sessionId}/sets/${setId}`, {
      method: 'DELETE',
    });
  },

  completeSession(
    sessionId: number,
    payload?: CompleteSessionRequest,
  ): Promise<SessionSummaryResponse> {
    return request<SessionSummaryResponse>(
      `/api/v1/sessions/${sessionId}/complete`,
      {
        method: 'PATCH',
        body: payload !== undefined ? JSON.stringify(payload) : undefined,
      },
    );
  },

  abandonSession(
    sessionId: number,
    payload?: AbandonSessionRequest,
  ): Promise<SessionResponse> {
    return request<SessionResponse>(`/api/v1/sessions/${sessionId}/abandon`, {
      method: 'PATCH',
      body: payload !== undefined ? JSON.stringify(payload) : undefined,
    });
  },
};
