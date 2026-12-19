CREATE TABLE ai_analyses (
    validation_result_id uuid PRIMARY KEY REFERENCES validation_results(id) ON DELETE CASCADE,
    attempt_id uuid NOT NULL,
    revision bigint NOT NULL,
    status varchar(16) NOT NULL CHECK (status IN ('PROCESSING', 'COMPLETED', 'FAILED')),
    provider varchar(24) NOT NULL,
    model_name varchar(96) NOT NULL,
    prompt_version varchar(64) NOT NULL,
    schema_version varchar(64) NOT NULL,
    created_at timestamptz NOT NULL,
    finished_at timestamptz,
    processing_duration_ms bigint CHECK (processing_duration_ms >= 0),
    input_tokens integer CHECK (input_tokens >= 0),
    output_tokens integer CHECK (output_tokens >= 0),
    thinking_tokens integer CHECK (thinking_tokens >= 0),
    error_code varchar(40),
    analysis_json jsonb CHECK (jsonb_typeof(analysis_json) = 'object'),
    CONSTRAINT analysis_lifecycle CHECK (
        (status = 'PROCESSING' AND finished_at IS NULL AND processing_duration_ms IS NULL
            AND analysis_json IS NULL AND error_code IS NULL)
        OR (status = 'COMPLETED' AND finished_at IS NOT NULL AND processing_duration_ms IS NOT NULL
            AND analysis_json IS NOT NULL AND error_code IS NULL)
        OR (status = 'FAILED' AND finished_at IS NOT NULL AND processing_duration_ms IS NOT NULL
            AND analysis_json IS NULL AND error_code IS NOT NULL)
    )
);
