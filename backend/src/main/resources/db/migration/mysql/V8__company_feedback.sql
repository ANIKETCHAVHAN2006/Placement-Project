-- Company feedback after drives (change 10)

create table drive_feedback (
        allow_quote bit not null,
        aptitude integer,
        arrangements integer,
        attitude integer,
        communication integer,
        coordination integer,
        hires_next_year integer,
        hospitality integer,
        overall integer,
        quote_approved bit not null,
        technical integer,
        company_id bigint,
        expires_at datetime(6),
        id bigint not null auto_increment,
        opportunity_id bigint not null,
        reminder_sent_at datetime(6),
        requested_at datetime(6),
        submitted_at datetime(6),
        submitted_via varchar(10),
        would_return varchar(10),
        token_hash varchar(64),
        quote_approved_by varchar(100),
        requested_by varchar(100),
        respondent_name varchar(150),
        respondent_role varchar(150),
        sent_to varchar(200),
        quote varchar(500),
        arrangement_comments varchar(2000),
        skills_gap varchar(2000),
        strengths varchar(2000),
        suggestions varchar(2000),
        primary key (id)
    ) engine=InnoDB;

alter table drive_feedback 
       add constraint uk_feedback_opp unique (opportunity_id);

alter table drive_feedback 
       add constraint uk_feedback_token unique (token_hash);
