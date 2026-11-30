
    create table ai_alerts (
        actual_amount float(53),
        detection_date date not null,
        expected_date date,
        max_acceptable float(53),
        reference_mu float(53),
        score float(53) not null,
        created_at timestamp(6) with time zone not null,
        anomaly_id uuid,
        connector_id uuid,
        document_id uuid,
        id uuid not null,
        pipeline_id uuid not null,
        series_id uuid not null,
        tenant_id uuid not null,
        anomaly_type varchar(255) not null check ((anomaly_type in ('AMOUNT','RHYTHM_EXTRA','MISSING','BUDGET_MONTHLY_OVERRUN','BUDGET_ANNUAL_OVERRUN','VOLUME_SPIKE'))),
        explanation TEXT,
        external_id varchar(255),
        severity varchar(255) not null check ((severity in ('OK','ALERTE','CRITIQUE'))),
        status varchar(255) not null check ((status in ('PENDING','CONFIRMED','REJECTED','IGNORED'))),
        primary key (id)
    );

    create table ai_anomalies (
        max_acceptable float(53),
        reference_mu float(53),
        score float(53) not null,
        detected_at timestamp(6) with time zone not null,
        document_id uuid,
        id uuid not null,
        series_id uuid not null,
        tenant_id uuid not null,
        anomaly_type varchar(255) check ((anomaly_type in ('AMOUNT','RHYTHM_EXTRA','MISSING','BUDGET_MONTHLY_OVERRUN','BUDGET_ANNUAL_OVERRUN','VOLUME_SPIKE'))),
        explanation TEXT,
        severity varchar(255) not null check ((severity in ('OK','ALERTE','CRITIQUE'))),
        status varchar(255) not null check ((status in ('PENDING','TREATED'))),
        primary key (id)
    );

    create table ai_audit_logs (
        created_at timestamp(6) with time zone not null,
        id uuid not null,
        tenant_id uuid,
        actor varchar(120),
        detail varchar(1000),
        action varchar(255) not null,
        primary key (id)
    );

    create table ai_budget_allocations (
        allocated_amount float(53) not null,
        fiscal_year integer not null,
        period_end date not null,
        period_start date not null,
        created_at timestamp(6) with time zone not null,
        updated_at timestamp(6) with time zone not null,
        connector_id uuid not null,
        id uuid not null,
        tenant_id uuid not null,
        budget_axis_key varchar(255) not null,
        currency varchar(255),
        external_id varchar(255) not null,
        label varchar(255),
        source_key varchar(255),
        extra_data TEXT,
        primary key (id)
    );

    create table ai_documents (
        amount float(53) not null,
        document_date date not null,
        ignored boolean not null,
        is_final boolean default false not null,
        created_at timestamp(6) with time zone not null,
        imported_at timestamp(6) with time zone not null,
        received_date timestamp(6) with time zone,
        validation_date timestamp(6) with time zone,
        connector_id uuid,
        id uuid not null,
        pipeline_id uuid not null,
        series_id uuid,
        tenant_id uuid not null,
        record_type varchar(24) check ((record_type in ('INVOICE','COMMANDE','RECEPTION','CONTRACT','OTHER'))),
        source_status varchar(255),
        created_by varchar(255) not null,
        external_id varchar(255),
        extra_data TEXT,
        ignore_reason varchar(255),
        group_label varchar(255),
        group_key varchar(255) not null,
        source_key varchar(255) not null,
        budget_axis_key varchar(255),
        source varchar(255),
        status varchar(255) check ((status in ('ACTIVE','NOISE','DUPLICATE','SKIPPED','UNMATCHED','ANOMALY','TREATED'))),
        primary key (id)
    );

    create table ai_erp_connectors (
        mapping_locked boolean not null,
        created_at timestamp(6) with time zone not null,
        id uuid not null,
        api_auth_header varchar(255),
        api_auth_token TEXT,
        api_endpoint TEXT,
        auth_config_json TEXT,
        auth_type varchar(255) not null,
        budget_template_json TEXT,
        color varchar(255),
        connection_type varchar(255),
        connector_type varchar(255) not null check ((connector_type in ('ERP','WMS','API','OTHER'))),
        csv_sources_json TEXT,
        description TEXT,
        extra_fields_json TEXT,
        family_key varchar(64),
        field_mapping_json TEXT,
        final_statuses_json TEXT,
        import_status_column varchar(255),
        import_statuses_json TEXT,
        jdbc_driver_class varchar(255),
        jdbc_password varchar(255),
        jdbc_url TEXT,
        jdbc_username varchar(255),
        logo varchar(255),
        name varchar(255) not null unique,
        pipeline_templates_json TEXT,
        provisional_statuses_json TEXT,
        public_key TEXT,
        schema_conditions_json TEXT,
        schema_joins_json TEXT,
        schema_tables_json TEXT,
        status varchar(255) not null check ((status in ('ACTIVE','INACTIVE','ERROR'))),
        tenant_defaults_json TEXT,
        widget_config_json TEXT,
        primary key (id)
    );

    create table ai_feedback (
        new_tolerance_days integer,
        new_tolerance_pct float(53),
        old_tolerance_days integer,
        old_tolerance_pct float(53),
        created_at timestamp(6) with time zone not null,
        alert_id uuid not null,
        id uuid not null,
        pipeline_id uuid,
        series_id uuid not null,
        tenant_id uuid not null,
        comment TEXT,
        decision varchar(255) not null check ((decision in ('PENDING','CONFIRMED','REJECTED','IGNORED'))),
        primary key (id)
    );

    create table ai_pipeline_run_logs (
        amount float(53),
        document_date date,
        created_at timestamp(6) with time zone not null,
        id uuid not null,
        run_id uuid not null,
        tenant_id uuid not null,
        category varchar(255),
        group_key varchar(255),
        errors_json TEXT,
        raw_data_json TEXT,
        raw_summary varchar(255),
        reason TEXT,
        status varchar(255) not null check ((status in ('SUCCESS','FAILED','SKIPPED'))),
        primary key (id)
    );

    create table ai_pipeline_runs (
        alerts_created integer,
        anomalies_detected integer,
        config_version integer,
        documents_duplicates integer,
        documents_filtered integer,
        documents_imported integer,
        documents_skipped integer,
        finished_at timestamp(6) with time zone,
        started_at timestamp(6) with time zone not null,
        id uuid not null,
        pipeline_id uuid not null,
        tenant_id uuid not null,
        analysis_engine varchar(255),
        engine_error TEXT,
        error_message TEXT,
        python_executable varchar(255),
        status varchar(255) not null check ((status in ('SUCCESS','EMPTY','FAILED'))),
        primary key (id)
    );

    create table ai_pipelines (
        active boolean not null,
        config_version integer,
        is_custom boolean,
        last_cursor_date date,
        created_at timestamp(6) with time zone not null,
        last_run_at timestamp(6) with time zone,
        updated_at timestamp(6) with time zone not null,
        connector_id uuid,
        id uuid not null,
        tenant_id uuid not null,
        config_json TEXT not null,
        external_id varchar(255),
        last_cursor_key varchar(255),
        name varchar(255) not null,
        pipeline_kind varchar(255) not null check ((pipeline_kind in ('FACTURE','COMMANDE','CUSTOM'))),
        source_type varchar(255) not null check ((source_type in ('CSV','JDBC','API'))),
        status varchar(255) not null check ((status in ('DRAFT','ACTIVE','PAUSED'))),
        template_key varchar(255),
        primary key (id)
    );

    create table ai_series (
        active boolean not null,
        cv float(53) not null,
        forecast_start_today boolean not null,
        last_date date,
        last_received_date date,
        last_validated_date date,
        median_gap_days integer,
        mu float(53) not null,
        n integer not null,
        sigma float(53) not null,
        tolerance_days integer not null,
        tolerance_pct float(53) not null,
        use_seasonality boolean not null,
        updated_at timestamp(6) with time zone,
        connector_id uuid,
        id uuid not null,
        pipeline_id uuid not null,
        state varchar(16) not null check ((state in ('LEARNING','READY','DORMANT'))),
        tenant_id uuid not null,
        external_id varchar(255),
        group_cols TEXT not null,
        group_key_extras TEXT,
        group_label varchar(255),
        group_key varchar(255) not null,
        monthly_mu TEXT,
        primary key (id)
    );

    create table ai_tenant_activation_jobs (
        pipelines_completed integer,
        pipelines_failed integer,
        pipelines_total integer,
        total_alerts_created integer,
        total_anomalies_detected integer,
        total_rows_imported integer,
        total_rows_skipped integer,
        total_series_built integer,
        created_at timestamp(6) with time zone not null,
        finished_at timestamp(6) with time zone,
        started_at timestamp(6) with time zone,
        connector_id uuid not null,
        id uuid not null,
        tenant_id uuid not null,
        error_message TEXT,
        external_id varchar(255) not null,
        report_json TEXT,
        status varchar(255) not null check ((status in ('PENDING','RUNNING','PARTIAL_SUCCESS','SUCCESS','FAILED'))),
        primary key (id)
    );

    create table ai_tenant_activation_pipeline_jobs (
        alerts_created integer,
        anomalies_detected integer,
        rows_imported integer,
        rows_skipped integer,
        series_built integer,
        finished_at timestamp(6) with time zone,
        started_at timestamp(6) with time zone,
        activation_job_id uuid not null,
        id uuid not null,
        pipeline_id uuid,
        error_message TEXT,
        status varchar(255) not null check ((status in ('PENDING','RUNNING','PARTIAL_SUCCESS','SUCCESS','FAILED'))),
        template_key varchar(255) not null,
        primary key (id)
    );

    create table ai_tenant_erp_connections (
        active boolean not null,
        created_at timestamp(6) with time zone not null,
        last_synced_at timestamp(6) with time zone,
        connector_id uuid not null,
        id uuid not null,
        last_activation_job_id uuid,
        tenant_id uuid not null,
        activation_status varchar(255),
        budget_template_json TEXT,
        external_id varchar(255) not null,
        group_by_overrides_json TEXT,
        notes TEXT,
        processed_templates_json TEXT,
        source_jdbc_url TEXT,
        source_jdbc_username varchar(255),
        source_jdbc_password TEXT,
        tenant_external_label varchar(255),
        primary key (id),
        unique (tenant_id, connector_id),
        unique (connector_id, external_id)
    );

    create table ai_tenants (
        active boolean not null,
        automation_enabled boolean default true not null,
        created_at timestamp(6) with time zone not null,
        id uuid not null,
        color varchar(255),
        email varchar(255) unique,
        name varchar(255) not null unique,
        password_hash varchar(255),
        role varchar(255) check ((role in ('ADMIN','TENANT'))),
        username varchar(255) unique,
        primary key (id)
    );

    create index idx_alerts_tenant 
       on ai_alerts (tenant_id);

    create index idx_alerts_series 
       on ai_alerts (series_id);

    create index idx_alerts_status 
       on ai_alerts (status);

    create index idx_anomalies_tenant 
       on ai_anomalies (tenant_id);

    create index idx_anomalies_document 
       on ai_anomalies (document_id);

    create index idx_anomalies_series 
       on ai_anomalies (series_id);

    create index idx_budget_alloc_tenant 
       on ai_budget_allocations (tenant_id);

    create index idx_budget_alloc_connector 
       on ai_budget_allocations (connector_id);

    create index idx_budget_alloc_axis 
       on ai_budget_allocations (budget_axis_key);

    create index idx_budget_alloc_fiscal 
       on ai_budget_allocations (fiscal_year);

    create index idx_documents_tenant 
       on ai_documents (tenant_id);

    create index idx_documents_group_key 
       on ai_documents (group_key);

    create index idx_documents_budget_axis_key 
       on ai_documents (budget_axis_key);

    create index idx_documents_source_key 
       on ai_documents (source_key);

    create index idx_documents_date 
       on ai_documents (document_date);

    create index idx_documents_pipeline 
       on ai_documents (pipeline_id);

    create index idx_feedback_tenant 
       on ai_feedback (tenant_id);

    create index idx_feedback_alert 
       on ai_feedback (alert_id);

    create index idx_run_logs_run 
       on ai_pipeline_run_logs (run_id);

    create index idx_runs_tenant 
       on ai_pipeline_runs (tenant_id);

    create index idx_runs_pipeline 
       on ai_pipeline_runs (pipeline_id);

    create index idx_pipelines_tenant 
       on ai_pipelines (tenant_id);

    create index idx_series_tenant 
       on ai_series (tenant_id);

    create index idx_series_group_key 
       on ai_series (group_key);

    create index idx_series_pipeline 
       on ai_series (pipeline_id);

    create index idx_act_jobs_tenant 
       on ai_tenant_activation_jobs (tenant_id);

    create index idx_act_jobs_connector 
       on ai_tenant_activation_jobs (connector_id);

    create index idx_act_jobs_status 
       on ai_tenant_activation_jobs (status);

    create index idx_pl_jobs_activation 
       on ai_tenant_activation_pipeline_jobs (activation_job_id);

    create index idx_pl_jobs_status 
       on ai_tenant_activation_pipeline_jobs (status);

    alter table if exists ai_alerts 
       add constraint FK1nw24y7w5y62pm6bj2x7uv8eu 
       foreign key (anomaly_id) 
       references ai_anomalies;
