-- Coding practice and timed coding tests (change 7)

create table coding_attempts (
        deadline datetime(6) not null,
        finished_at datetime(6),
        id bigint not null auto_increment,
        started_at datetime(6),
        student_id bigint not null,
        test_id bigint not null,
        primary key (id)
    ) engine=InnoDB;

create table coding_problems (
        published bit not null,
        test_only bit not null,
        time_limit_ms integer not null,
        created_at datetime(6),
        id bigint not null auto_increment,
        updated_at datetime(6),
        difficulty varchar(10) not null,
        title varchar(150) not null,
        tags varchar(500),
        constraints_text varchar(2000),
        input_format varchar(2000),
        output_format varchar(2000),
        created_by varchar(255),
        statement text,
        hidden longtext,
        samples longtext,
        primary key (id)
    ) engine=InnoDB;

create table coding_submissions (
        passed integer not null,
        time_ms integer not null,
        total integer not null,
        attempt_id bigint,
        created_at datetime(6),
        id bigint not null auto_increment,
        problem_id bigint not null,
        student_id bigint not null,
        language varchar(10) not null,
        verdict varchar(20) not null,
        code longtext,
        primary key (id)
    ) engine=InnoDB;

create table coding_tests (
        duration_minutes integer not null,
        passout_year integer,
        published bit not null,
        closes_at datetime(6) not null,
        created_at datetime(6),
        id bigint not null auto_increment,
        opens_at datetime(6) not null,
        title varchar(150) not null,
        departments varchar(1000),
        problem_ids varchar(1000),
        instructions varchar(2000),
        created_by varchar(255),
        primary key (id)
    ) engine=InnoDB;

alter table coding_attempts 
       add constraint uk_coding_attempt unique (test_id, student_id);

create index idx_coding_sub_student 
       on coding_submissions (student_id, problem_id);

create index idx_coding_sub_attempt 
       on coding_submissions (attempt_id);
