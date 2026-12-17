CREATE TABLE startup_ideas (
    id uuid PRIMARY KEY,
    startup_name varchar(120) NOT NULL CHECK (btrim(startup_name) <> ''),
    problem_statement varchar(2000) NOT NULL CHECK (btrim(problem_statement) <> ''),
    proposed_solution varchar(2000) NOT NULL CHECK (btrim(proposed_solution) <> ''),
    target_customers varchar(500) NOT NULL CHECK (btrim(target_customers) <> ''),
    target_country varchar(100) NOT NULL CHECK (btrim(target_country) <> ''),
    industry varchar(100) NOT NULL CHECK (btrim(industry) <> ''),
    revenue_model varchar(500) NOT NULL CHECK (btrim(revenue_model) <> ''),
    created_at timestamptz NOT NULL
);

CREATE TABLE validation_results (
    id uuid PRIMARY KEY,
    startup_idea_id uuid NOT NULL UNIQUE REFERENCES startup_ideas(id),
    total_score numeric(4,1) NOT NULL CHECK (total_score BETWEEN 0 AND 100),
    classification varchar(120) NOT NULL,
    strongest_factor varchar(80) NOT NULL,
    weakest_factor varchar(80) NOT NULL,
    ratings_source varchar(40) NOT NULL,
    methodology_version varchar(32) NOT NULL,
    limitations varchar(500) NOT NULL,
    created_at timestamptz NOT NULL
);

CREATE INDEX validation_history_idx ON validation_results (created_at DESC, id DESC);

CREATE TABLE evaluation_breakdowns (
    validation_result_id uuid NOT NULL REFERENCES validation_results(id) ON DELETE CASCADE,
    evaluation_factor varchar(80) NOT NULL,
    factor_label varchar(120) NOT NULL,
    factor_position integer NOT NULL CHECK (factor_position >= 0),
    rating integer NOT NULL CHECK (rating BETWEEN 0 AND 10),
    weight integer NOT NULL CHECK (weight BETWEEN 1 AND 100),
    weighted_contribution numeric(4,1) NOT NULL CHECK (weighted_contribution BETWEEN 0 AND weight),
    PRIMARY KEY (validation_result_id, evaluation_factor),
    UNIQUE (validation_result_id, factor_position)
);
