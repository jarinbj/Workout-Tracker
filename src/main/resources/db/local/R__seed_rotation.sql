INSERT INTO users (name)
VALUES ('Default User')
ON CONFLICT (name) DO NOTHING;

INSERT INTO workout_days (user_id, name, rotation_order)
SELECT
    u.id,
    v.name,
    v.rotation_order
FROM users u
CROSS JOIN (
    VALUES
        ('Chest & Triceps',        1),
        ('Back & Biceps',          2),
        ('Legs & Lower Body',      3),
        ('Shoulders & Upper Body', 4),
        ('Cardio & Core',          5)
) AS v(name, rotation_order)
WHERE u.name = 'Default User'
ON CONFLICT DO NOTHING;

INSERT INTO exercises (user_id, workout_day_id, name, muscle_group, equipment_type, default_notes)
SELECT
    wd.user_id,
    wd.id,
    v.name,
    v.muscle_group,
    v.equipment_type,
    v.default_notes
FROM (
         VALUES
             -- Chest & Triceps
             ('Chest & Triceps',        'Chest Press Machine',                    'Chest',                'MACHINE',  'Goal: 4 x 8-10'),
             ('Chest & Triceps',        'Incline Chest Press Machine',            'Upper Chest',          'MACHINE',  'Goal: 3 x 10-12'),
             ('Chest & Triceps',        'Pec Deck / Seated Fly Machine',          'Chest',                'MACHINE',  'Goal: 3 x 12-15'),
             ('Chest & Triceps',        'Triceps Extension Machine',              'Triceps',              'MACHINE',  'Goal: 4 x 10-12'),
             ('Chest & Triceps',        'Assisted Dip Machine',                   'Triceps',              'MACHINE',  'Goal: 3 x 10-12'),

             -- Back & Biceps
             ('Back & Biceps',          'Lat Pulldown Machine',                   'Lats',                 'MACHINE',  'Goal: 4 x 8-10'),
             ('Back & Biceps',          'Seated Row Machine',                     'Mid Back',             'MACHINE',  'Goal: 4 x 10-12'),
             ('Back & Biceps',          'Assisted Chin-Up Machine',               'Back & Biceps',        'MACHINE',  'Goal: 3 x 8-10'),
             ('Back & Biceps',          'Preacher Curl Machine',                  'Biceps',               'MACHINE',  'Goal: 4 x 10-12'),
             ('Back & Biceps',          'Seated Biceps Curl Machine',             'Biceps',               'MACHINE',  'Goal: 3 x 12-15'),

             -- Legs & Lower Body
             ('Legs & Lower Body',      'Seated Leg Press Machine',               'Quads',                'MACHINE',  'Goal: 4 x 8-10'),
             ('Legs & Lower Body',      'Leg Extension Machine',                  'Quads',                'MACHINE',  'Goal: 4 x 12-15'),
             ('Legs & Lower Body',      'Leg Curl Machine (Seated or Lying)',     'Hamstrings',           'MACHINE',  'Goal: 4 x 10-12; note: 60-70 lb difference between machines'),
             ('Legs & Lower Body',      'Machine Calf Raise',                     'Calves',               'MACHINE',  'Goal: 4 x 15-20'),
             ('Legs & Lower Body',      'Hip Abductor Machine (Push Out)',        'Glutes / Outer Thigh', 'MACHINE',  'Goal: 3 x 12-15'),
             ('Legs & Lower Body',      'Hip Adductor Machine (Squeeze In)',      'Inner Thigh',          'MACHINE',  'Goal: 3 x 12-15; slot 7'),

             -- Shoulders & Upper Body
             ('Shoulders & Upper Body', 'Seated Overhead Shoulder Press Machine', 'Shoulders',            'MACHINE',  'Goal: 4 x 8-10'),
             ('Shoulders & Upper Body', 'Machine Lateral Raise',                  'Side Delts',           'MACHINE',  'Goal: 4 x 12-15'),
             ('Shoulders & Upper Body', 'Reverse Pec Deck (Rear Delts)',          'Rear Delts',           'MACHINE',  'Goal: 4 x 12-15'),
             ('Shoulders & Upper Body', 'Dumbbell Shrugs',                        'Traps',                'DUMBBELL', 'Goal: 3 x 12-15'),
             ('Shoulders & Upper Body', 'Seated Dumbbell Wrist Curls',            'Forearms',             'DUMBBELL', 'Goal: 3 x 15-20'),

             -- Cardio & Core
             ('Cardio & Core',          'Abdominal Crunch Machine',               'Core',                 'MACHINE',  'Goal: 4 x 15-20'),
             ('Cardio & Core',          'Torso Rotation Machine',                 'Obliques',             'MACHINE',  'Goal: 3 x 12-15 per side'),
             ('Cardio & Core',          'Stair Climber',                          'Cardio',               'CARDIO',   'Goal: 20 mins @ moderate pace')
     ) AS v(day_name, name, muscle_group, equipment_type, default_notes)
         JOIN users u
              ON u.name = 'Default User'
         JOIN workout_days wd
              ON wd.user_id = u.id
             AND wd.name = v.day_name
ON CONFLICT (workout_day_id, name) DO NOTHING;
