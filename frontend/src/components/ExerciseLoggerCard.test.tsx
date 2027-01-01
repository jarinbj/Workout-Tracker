import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { SessionSetDetailResponse } from '../api/types';
import { ExerciseLoggerCard, type LoggerExercise } from './ExerciseLoggerCard';

afterEach(() => {
  cleanup();
});

function makeExercise(overrides: Partial<LoggerExercise> = {}): LoggerExercise {
  return {
    id: 1,
    name: 'Chest Press Machine',
    muscleGroup: 'Chest',
    equipmentType: 'MACHINE',
    defaultNotes: null,
    lastPerformedAt: '2026-12-28T18:00:00Z',
    lastSessionSets: [
      { setNumber: 1, weightLbs: 135, reps: 10, durationSeconds: null },
    ],
    isOffDay: false,
    ...overrides,
  };
}

function makeLoggedSet(
  overrides: Partial<SessionSetDetailResponse> = {},
): SessionSetDetailResponse {
  return {
    id: 101,
    exerciseId: 1,
    exerciseName: 'Chest Press Machine',
    muscleGroup: 'Chest',
    equipmentType: 'MACHINE',
    setNumber: 1,
    weightLbs: 135,
    reps: 10,
    durationSeconds: null,
    loggedAt: '2026-12-31T18:00:00Z',
    ...overrides,
  };
}

describe('ExerciseLoggerCard', () => {
  it('preserves typed Weight (lbs) edits made while MACHINE Log Set is in flight', async () => {
    let resolveLogSet!: (ok: boolean) => void;
    const onLogSet = vi.fn(
      () =>
        new Promise<boolean>((resolve) => {
          resolveLogSet = resolve;
        }),
    );

    const exercise = makeExercise();
    const { container, rerender } = render(
      <ExerciseLoggerCard
        exercise={exercise}
        loggedSets={[]}
        prMetadata={{}}
        readOnly={false}
        deletingSetIds={new Set()}
        onLogSet={onLogSet}
        onDeleteSet={vi.fn(async () => {})}
      />,
    );

    const weightInput = container.querySelector(
      'input[inputmode="decimal"]',
    ) as HTMLInputElement;
    expect(weightInput.value).toBe('135');

    // Start logging Set 1 (135 x 10)
    fireEvent.click(screen.getByRole('button', { name: /Log Set 1/i }));
    expect(onLogSet).toHaveBeenCalledTimes(1);

    // While POST /sets is in flight, type a new weight directly into Weight (lbs)
    fireEvent.change(weightInput, { target: { value: '145' } });
    expect(weightInput.value).toBe('145');

    // Resolve POST /sets and append the newly logged 135 x 10 set
    await act(async () => {
      resolveLogSet(true);
      await Promise.resolve();
    });

    rerender(
      <ExerciseLoggerCard
        exercise={exercise}
        loggedSets={[makeLoggedSet({ id: 201, weightLbs: 135, reps: 10 })]}
        prMetadata={{}}
        readOnly={false}
        deletingSetIds={new Set()}
        onLogSet={onLogSet}
        onDeleteSet={vi.fn(async () => {})}
      />,
    );

    // Typed in-flight weight must remain 145 (NOT snapped back to 135)
    expect(weightInput.value).toBe('145');
  });

  it('preserves rapid +5 stepper edits made while Log Set is in flight', async () => {
    let resolveLogSet!: (ok: boolean) => void;
    const onLogSet = vi.fn(
      () =>
        new Promise<boolean>((resolve) => {
          resolveLogSet = resolve;
        }),
    );

    const exercise = makeExercise();
    const { container, rerender } = render(
      <ExerciseLoggerCard
        exercise={exercise}
        loggedSets={[]}
        prMetadata={{}}
        readOnly={false}
        deletingSetIds={new Set()}
        onLogSet={onLogSet}
        onDeleteSet={vi.fn(async () => {})}
      />,
    );

    const weightInput = container.querySelector(
      'input[inputmode="decimal"]',
    ) as HTMLInputElement;
    fireEvent.click(screen.getByRole('button', { name: /Log Set 1/i }));

    // Tap +5 twice in rapid succession while in flight
    const plus5 = screen.getByRole('button', {
      name: /Increase weight by 5 lbs/i,
    });
    fireEvent.click(plus5);
    fireEvent.click(plus5);
    expect(weightInput.value).toBe('145');

    await act(async () => {
      resolveLogSet(true);
      await Promise.resolve();
    });

    rerender(
      <ExerciseLoggerCard
        exercise={exercise}
        loggedSets={[makeLoggedSet({ id: 202, weightLbs: 135, reps: 10 })]}
        prMetadata={{}}
        readOnly={false}
        deletingSetIds={new Set()}
        onLogSet={onLogSet}
        onDeleteSet={vi.fn(async () => {})}
      />,
    );

    expect(weightInput.value).toBe('145');
  });

  it('resets a 0-set CARDIO exercise to Reps mode when changed to MACHINE mid-session', () => {
    const cardioExercise = makeExercise({
      id: 9,
      name: 'Stair Climber',
      muscleGroup: 'Cardio',
      equipmentType: 'CARDIO',
      lastPerformedAt: null,
      lastSessionSets: [],
    });

    const { rerender } = render(
      <ExerciseLoggerCard
        exercise={cardioExercise}
        loggedSets={[]}
        prMetadata={{}}
        readOnly={false}
        deletingSetIds={new Set()}
        onLogSet={vi.fn(async () => true)}
        onDeleteSet={vi.fn(async () => {})}
      />,
    );

    expect(screen.getByText('Minutes')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Reps' })).toBeNull();

    rerender(
      <ExerciseLoggerCard
        exercise={{ ...cardioExercise, equipmentType: 'MACHINE' }}
        loggedSets={[]}
        prMetadata={{}}
        readOnly={false}
        deletingSetIds={new Set()}
        onLogSet={vi.fn(async () => true)}
        onDeleteSet={vi.fn(async () => {})}
      />,
    );

    const repsToggle = screen.getByRole('button', { name: 'Reps' });
    expect(repsToggle.getAttribute('aria-pressed')).toBe('true');
    expect(screen.getByText('Weight (lbs)')).toBeTruthy();
  });

  it('preserves manual Time mode on a BODYWEIGHT exercise when its sole timed set is undone', () => {
    const plank = makeExercise({
      id: 12,
      name: 'Plank',
      muscleGroup: 'Core',
      equipmentType: 'BODYWEIGHT',
      lastPerformedAt: null,
      lastSessionSets: [],
    });
    const timedSet = makeLoggedSet({
      id: 301,
      exerciseId: 12,
      exerciseName: 'Plank',
      muscleGroup: 'Core',
      equipmentType: 'BODYWEIGHT',
      weightLbs: null,
      reps: null,
      durationSeconds: 60,
    });

    const { rerender } = render(
      <ExerciseLoggerCard
        exercise={plank}
        loggedSets={[timedSet]}
        prMetadata={{}}
        readOnly={false}
        deletingSetIds={new Set()}
        onLogSet={vi.fn(async () => true)}
        onDeleteSet={vi.fn(async () => {})}
      />,
    );

    expect(
      screen.getByRole('button', { name: 'Time' }).getAttribute('aria-pressed'),
    ).toBe('true');

    // Undo the sole timed set
    rerender(
      <ExerciseLoggerCard
        exercise={plank}
        loggedSets={[]}
        prMetadata={{}}
        readOnly={false}
        deletingSetIds={new Set()}
        onLogSet={vi.fn(async () => true)}
        onDeleteSet={vi.fn(async () => {})}
      />,
    );

    expect(
      screen.getByRole('button', { name: 'Time' }).getAttribute('aria-pressed'),
    ).toBe('true');
  });

  it('disables Undo buttons independently per set id via deletingSetIds', () => {
    const sets = [
      makeLoggedSet({ id: 101, setNumber: 1 }),
      makeLoggedSet({ id: 102, setNumber: 2 }),
    ];

    const { rerender } = render(
      <ExerciseLoggerCard
        exercise={makeExercise()}
        loggedSets={sets}
        prMetadata={{}}
        readOnly={false}
        deletingSetIds={new Set([101, 102])}
        onLogSet={vi.fn(async () => true)}
        onDeleteSet={vi.fn(async () => {})}
      />,
    );

    const undo1 = screen.getByRole('button', {
      name: /Undo set 1 for Chest Press Machine/i,
    }) as HTMLButtonElement;
    const undo2 = screen.getByRole('button', {
      name: /Undo set 2 for Chest Press Machine/i,
    }) as HTMLButtonElement;

    expect(undo1.disabled).toBe(true);
    expect(undo2.disabled).toBe(true);

    rerender(
      <ExerciseLoggerCard
        exercise={makeExercise()}
        loggedSets={sets}
        prMetadata={{}}
        readOnly={false}
        deletingSetIds={new Set([101])}
        onLogSet={vi.fn(async () => true)}
        onDeleteSet={vi.fn(async () => {})}
      />,
    );

    expect(undo1.disabled).toBe(true);
    expect(undo2.disabled).toBe(false);
  });
});
