-- PlaceHub database, version 1: the full structure as of the go-live release (generated from the JPA entities).
-- Status-type columns are plain varchar (no database enum or value list), so adding a value in the code
-- never needs a database change.
-- Never edit a migration that has already run on a server. Add a new V<n>__description.sql instead (see README).

    create table alumni_referral_interests (
        batch integer,
        resume_shared bit not null,
        created_at datetime(6),
        id bigint not null auto_increment,
        referral_id bigint,
        resume_document_id bigint,
        student_id bigint,
        note varchar(500),
        college_email varchar(255),
        department varchar(255),
        student_name varchar(255),
        primary key (id)
    ) engine=InnoDB;

    create table alumni_referrals (
        alumnus_batch integer,
        deadline date,
        show_email bit not null,
        alumnus_student_id bigint,
        created_at datetime(6),
        id bigint not null auto_increment,
        link varchar(500),
        alumnus_department varchar(255),
        alumnus_email varchar(255),
        alumnus_name varchar(255),
        company_name varchar(255),
        location varchar(255),
        role varchar(255),
        status varchar(255),
        description text,
        review_note text,
        primary key (id)
    ) engine=InnoDB;

    create table app_settings (
        setting_key varchar(255) not null,
        setting_value text,
        primary key (setting_key)
    ) engine=InnoDB;

    create table applications (
        appeared bit,
        applied_at datetime(6),
        checked_in_at datetime(6),
        id bigint not null auto_increment,
        opportunity_id bigint not null,
        resume_id bigint,
        slot_id bigint,
        student_id bigint not null,
        updated_at datetime(6),
        checked_in_by varchar(255),
        remarks varchar(255),
        status varchar(255),
        answers text,
        primary key (id)
    ) engine=InnoDB;

    create table audit_logs (
        at datetime(6),
        id bigint not null auto_increment,
        action varchar(255),
        actor varchar(255),
        details text,
        primary key (id)
    ) engine=InnoDB;

    create table companies (
        created_at datetime(6),
        id bigint not null auto_increment,
        company_size varchar(255),
        headquarters varchar(255),
        industry varchar(255),
        location varchar(255),
        logo_url varchar(255),
        name varchar(255) not null,
        sector varchar(255),
        website varchar(255),
        description text,
        what_they_do text,
        primary key (id)
    ) engine=InnoDB;

    create table data_requests (
        created_at datetime(6),
        handled_at datetime(6),
        id bigint not null auto_increment,
        student_id bigint,
        handled_by varchar(255),
        prn varchar(255),
        status varchar(255),
        student_name varchar(255),
        type varchar(255),
        reason text,
        response text,
        primary key (id)
    ) engine=InnoDB;

    create table debarments (
        automatic bit not null,
        created_at datetime(6),
        id bigint not null auto_increment,
        lifted_at datetime(6),
        student_id bigint not null,
        until datetime(6),
        created_by varchar(255),
        lifted_by varchar(255),
        lift_reason text,
        reason text,
        primary key (id)
    ) engine=InnoDB;

    create table documents (
        default_resume bit not null,
        id bigint not null auto_increment,
        size_bytes bigint,
        student_id bigint not null,
        uploaded_at datetime(6),
        category varchar(255),
        content_type varchar(255),
        doc_type varchar(255),
        file_name varchar(255),
        label varchar(255),
        storage_key varchar(255),
        verification_status varchar(255),
        primary key (id)
    ) engine=InnoDB;

    create table email_codes (
        attempts integer not null,
        used bit not null,
        created_at datetime(6),
        expires_at datetime(6),
        id bigint not null auto_increment,
        student_id bigint,
        code_hash varchar(255),
        email varchar(255),
        primary key (id)
    ) engine=InnoDB;

    create table help_ticket_messages (
        from_staff bit not null,
        created_at datetime(6),
        id bigint not null auto_increment,
        ticket_id bigint,
        author_name varchar(255),
        body text,
        primary key (id)
    ) engine=InnoDB;

    create table help_tickets (
        waiting_for_staff bit not null,
        created_at datetime(6),
        id bigint not null auto_increment,
        student_id bigint,
        updated_at datetime(6),
        subject varchar(200),
        category varchar(255),
        department varchar(255),
        status varchar(255),
        student_name varchar(255),
        student_prn varchar(255),
        primary key (id)
    ) engine=InnoDB;

    create table imported_notices (
        confidence float(53),
        duplicate_count integer,
        id bigint not null auto_increment,
        opportunity_id bigint,
        received_at datetime(6),
        reviewed_at datetime(6),
        content_hash varchar(64),
        headline varchar(600),
        category varchar(255),
        extractor_name varchar(255),
        review_notes varchar(255),
        reviewed_by varchar(255),
        sender varchar(255),
        source varchar(255),
        status varchar(255),
        subject varchar(255),
        extracted_json longtext,
        raw_text longtext,
        primary key (id)
    ) engine=InnoDB;

    create table interview_experiences (
        anonymous bit not null,
        company_id bigint,
        created_at datetime(6),
        id bigint not null auto_increment,
        reviewed_at datetime(6),
        student_id bigint,
        author_department varchar(255),
        author_name varchar(255),
        company_name varchar(255),
        difficulty varchar(255),
        outcome varchar(255),
        reviewed_by varchar(255),
        role varchar(255),
        status varchar(255),
        year_label varchar(255),
        experience text,
        review_note text,
        rounds text,
        tips text,
        primary key (id)
    ) engine=InnoDB;

    create table interview_slots (
        booked integer not null,
        capacity integer not null,
        ends_at datetime(6),
        id bigint not null auto_increment,
        opportunity_id bigint,
        starts_at datetime(6),
        version bigint not null,
        round varchar(255),
        venue varchar(255),
        primary key (id)
    ) engine=InnoDB;

    create table mock_attempts (
        late bit not null,
        score integer,
        total integer not null,
        ends_at datetime(6),
        id bigint not null auto_increment,
        started_at datetime(6),
        student_id bigint,
        submitted_at datetime(6),
        test_id bigint,
        answers text,
        primary key (id)
    ) engine=InnoDB;

    create table mock_tests (
        duration_minutes integer not null,
        published bit not null,
        created_at datetime(6),
        id bigint not null auto_increment,
        title varchar(200),
        company_name varchar(255),
        instructions text,
        questions text,
        primary key (id)
    ) engine=InnoDB;

    create table notification_preferences (
        email_enabled bit not null,
        push_enabled bit not null,
        whatsapp_enabled bit not null,
        id bigint not null auto_increment,
        student_id bigint not null,
        muted varchar(500),
        primary key (id)
    ) engine=InnoDB;

    create table notifications (
        read_flag bit not null,
        created_at datetime(6),
        id bigint not null auto_increment,
        student_id bigint not null,
        link varchar(255),
        title varchar(255),
        type varchar(255),
        message text,
        primary key (id)
    ) engine=InnoDB;

    create table offers (
        package_lpa float(53),
        reminder_sent bit not null,
        stipend_per_month integer,
        application_id bigint,
        company_id bigint,
        id bigint not null auto_increment,
        issued_at datetime(6),
        joining_date datetime(6),
        opportunity_id bigint,
        respond_by datetime(6),
        responded_at datetime(6),
        student_id bigint not null,
        company_name varchar(255),
        job_type varchar(255),
        letter_content_type varchar(255),
        letter_file_name varchar(255),
        letter_storage_key varchar(255),
        location varchar(255),
        responded_by varchar(255),
        role varchar(255),
        status varchar(255),
        tier varchar(255),
        response_note text,
        primary key (id)
    ) engine=InnoDB;

    create table opportunities (
        active_backlogs_allowed bit,
        diploma_allowed bit,
        duration_months integer,
        max_backlogs integer,
        min_cgpa float(53),
        min_percentage float(53),
        package_lpa float(53),
        package_max_lpa float(53),
        ppo_available bit not null,
        ppo_package_lpa float(53),
        stipend_per_month integer,
        unplaced_only bit,
        vacancies integer,
        aptitude_test_date datetime(6),
        company_id bigint not null,
        created_at datetime(6),
        drive_date datetime(6),
        group_discussion_date datetime(6),
        hr_interview_date datetime(6),
        id bigint not null auto_increment,
        imported_notice_id bigint,
        joining_date datetime(6),
        live_status_at datetime(6),
        notice_date datetime(6),
        presentation_date datetime(6),
        publish_at datetime(6),
        published_at datetime(6),
        registration_deadline datetime(6),
        registration_start datetime(6),
        result_date datetime(6),
        shortlist_date datetime(6),
        submitted_by_user_id bigint,
        technical_interview_date datetime(6),
        technical_test_date datetime(6),
        updated_at datetime(6),
        live_status varchar(300),
        academic_year varchar(255),
        application_link varchar(255),
        company_registration_link varchar(255),
        contact_email varchar(255),
        contact_person varchar(255),
        duration varchar(255),
        eligible_courses varchar(255),
        eligible_current_years varchar(255),
        eligible_passout_years varchar(255),
        gender_restriction varchar(255),
        internship_season varchar(255),
        job_type varchar(255),
        location varchar(255),
        role varchar(255),
        source varchar(255),
        status varchar(255),
        tier_override varchar(255),
        work_mode varchar(255),
        bond_details text,
        description text,
        eligible_colleges text,
        eligible_departments text,
        instructions text,
        other_requirements text,
        recruiter_note text,
        registration_questions text,
        primary key (id)
    ) engine=InnoDB;

    create table placements (
        package_lpa float(53),
        passout_year integer,
        placement_year integer,
        show_in_gallery bit not null,
        stipend_per_month integer,
        company_id bigint,
        created_at datetime(6),
        id bigint not null auto_increment,
        joining_date datetime(6),
        opportunity_id bigint,
        student_id bigint,
        academic_year varchar(255),
        college varchar(255),
        company_name varchar(255),
        department varchar(255),
        job_type varchar(255),
        location varchar(255),
        prn varchar(255),
        role varchar(255),
        student_name varchar(255),
        primary key (id)
    ) engine=InnoDB;

    create table prep_resources (
        company_id bigint,
        created_at datetime(6),
        id bigint not null auto_increment,
        title varchar(200),
        link varchar(500),
        company_name varchar(255),
        content_type varchar(255),
        created_by varchar(255),
        file_name varchar(255),
        kind varchar(255),
        storage_key varchar(255),
        year_label varchar(255),
        description text,
        primary key (id)
    ) engine=InnoDB;

    create table push_subscriptions (
        failures integer not null,
        created_at datetime(6),
        id bigint not null auto_increment,
        last_success_at datetime(6),
        student_id bigint,
        auth varchar(100),
        p256dh varchar(200),
        user_agent varchar(300),
        endpoint varchar(700) not null,
        primary key (id)
    ) engine=InnoDB;

    create table recruiter_enquiries (
        created_at datetime(6),
        id bigint not null auto_increment,
        company_name varchar(255),
        contact_name varchar(255),
        email varchar(255),
        hires varchar(255),
        ip varchar(255),
        phone varchar(255),
        roles varchar(255),
        status varchar(255),
        message text,
        note text,
        primary key (id)
    ) engine=InnoDB;

    create table recruiter_profiles (
        code_attempts integer not null,
        code_expires_at datetime(6),
        code_sent_at datetime(6),
        company_id bigint,
        created_at datetime(6),
        email_verified_at datetime(6),
        id bigint not null auto_increment,
        reviewed_at datetime(6),
        user_id bigint not null,
        code_hash varchar(255),
        company_name varchar(255),
        contact_name varchar(255),
        designation varchar(255),
        email varchar(255),
        phone varchar(255),
        reviewed_by varchar(255),
        status varchar(255),
        website varchar(255),
        review_note text,
        primary key (id)
    ) engine=InnoDB;

    create table reminder_logs (
        id bigint not null auto_increment,
        opportunity_id bigint,
        sent_at datetime(6),
        student_id bigint,
        window_key varchar(255),
        primary key (id)
    ) engine=InnoDB;

    create table student_profiles (
        id bigint not null auto_increment,
        student_id bigint not null,
        updated_at datetime(6),
        headline varchar(200),
        achievements text,
        certifications text,
        internships text,
        links text,
        projects text,
        schooling text,
        skills text,
        summary text,
        verified text,
        primary key (id)
    ) engine=InnoDB;

    create table students (
        active_backlogs integer,
        cgpa float(53),
        current_year integer,
        diploma_holder bit not null,
        passout_year integer,
        percentage float(53),
        public_gallery_consent bit not null,
        total_backlogs integer,
        consent_at datetime(6),
        email_verified_at datetime(6),
        erp_synced_at datetime(6),
        id bigint not null auto_increment,
        batch varchar(255),
        college varchar(255),
        college_email varchar(255),
        consent_version varchar(255),
        course varchar(255),
        department varchar(255),
        email varchar(255),
        gender varchar(255),
        mobile varchar(255),
        name varchar(255),
        photo_url varchar(255),
        placement_status varchar(255),
        prn varchar(255) not null,
        primary key (id)
    ) engine=InnoDB;

    create table user_sessions (
        revoked bit not null,
        created_at datetime(6),
        expires_at datetime(6),
        id bigint not null auto_increment,
        last_seen_at datetime(6),
        user_id bigint,
        session_id varchar(64) not null,
        user_agent varchar(300),
        ip varchar(255),
        method varchar(255),
        revoked_reason varchar(255),
        role varchar(255),
        primary key (id)
    ) engine=InnoDB;

    create table users (
        active bit not null,
        totp_enabled bit not null,
        id bigint not null auto_increment,
        last_login_at datetime(6),
        mfa_enabled_at datetime(6),
        student_id bigint,
        totp_last_step bigint not null,
        college varchar(255),
        department varchar(255),
        display_name varchar(255),
        email varchar(255),
        google_sub varchar(255),
        password_hash varchar(255),
        role varchar(255),
        totp_pending_secret varchar(255),
        totp_secret varchar(255),
        username varchar(255) not null,
        recovery_codes text,
        primary key (id)
    ) engine=InnoDB;

    alter table applications 
       add constraint UKrphqg8ct8icabo8kfplrdgm7a unique (student_id, opportunity_id);

    alter table companies 
       add constraint UK50ygfritln653mnfhxucoy8up unique (name);

    create index IDXpl7wa1fvcqpbd84o592mssmsd 
       on email_codes (student_id);

    create index IDXog0280s7shnxkjlunryt3fcyr 
       on imported_notices (content_hash);

    alter table notification_preferences 
       add constraint UKc577k5278831nrxv9x2p0hmhc unique (student_id);

    create index IDXcs22ew2g0h8mcq38br8jn2sm 
       on notifications (student_id);

    alter table push_subscriptions 
       add constraint UK6vabkyu7g789ehysoff7cfumf unique (endpoint);

    alter table recruiter_profiles 
       add constraint UKgju0uv9tit5jywakidv5cgunk unique (user_id);

    alter table reminder_logs 
       add constraint UKc7ewetceol8nqje0whj8gs2d1 unique (opportunity_id, student_id, window_key);

    alter table student_profiles 
       add constraint UKbhey0124ikags176pln84q1t0 unique (student_id);

    alter table students 
       add constraint UK661n2o5hyhpp2yc95ota1l3iu unique (college_email);

    alter table students 
       add constraint UKauby0eopx744825i1363mb929 unique (prn);

    create index IDX9gj3ftfxf5uar38kcnby1vkbk 
       on user_sessions (user_id);

    alter table user_sessions 
       add constraint UK9uvpji3428mskof5ng7p138sx unique (session_id);

    alter table users 
       add constraint UKqh3otyipv2k9hqte4a1abcyhq unique (student_id);

    alter table users 
       add constraint UK6dotkott2kjsp8vw4d0m25fb7 unique (email);

    alter table users 
       add constraint UKfla1a4b51hmn2n4kuw14u210i unique (google_sub);

    alter table users 
       add constraint UKr43af9ap4edm43mmtq01oddj6 unique (username);

    alter table applications 
       add constraint FK4i8k4h9dvh5yyy6iyns6txx92 
       foreign key (opportunity_id) 
       references opportunities (id);

    alter table applications 
       add constraint FKjq7xk62tkny0m1andmgownhhq 
       foreign key (resume_id) 
       references documents (id);

    alter table applications 
       add constraint FKbxjuiec753shgoyw6x0l8opn8 
       foreign key (student_id) 
       references students (id);

    alter table debarments 
       add constraint FKbro02iy1ydqan17x2s1p90knh 
       foreign key (student_id) 
       references students (id);

    alter table documents 
       add constraint FK1men4i9k1s1t8bfm9clnsv9ko 
       foreign key (student_id) 
       references students (id);

    alter table notifications 
       add constraint FKlchct0805t9w7mapbehsi6dcw 
       foreign key (student_id) 
       references students (id);

    alter table offers 
       add constraint FKbir6cn7d0owrm18h6gxmmck8u 
       foreign key (student_id) 
       references students (id);

    alter table opportunities 
       add constraint FKlmk1gpyhavuxpmwsmo6778rlk 
       foreign key (company_id) 
       references companies (id);

    alter table placements 
       add constraint FKpqgs8ma3em04xkp0regm7eycs 
       foreign key (company_id) 
       references companies (id);

    alter table placements 
       add constraint FK2tygjyb6yrri5k3yyua5g2jau 
       foreign key (student_id) 
       references students (id);

    alter table users 
       add constraint FKc8nfkx91xbh5fv7a02092q1ip 
       foreign key (student_id) 
       references students (id);
