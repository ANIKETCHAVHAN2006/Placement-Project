-- Drive planning: rooms and labs, room bookings, interview panels, the visiting team (change 9)

create table drive_visits (
        meals integer,
        pickup_needed bit not null,
        stay_needed bit not null,
        stay_nights integer,
        team_size integer,
        arrival_at datetime(6),
        departure_at datetime(6),
        id bigint not null auto_increment,
        opportunity_id bigint not null,
        recruiter_updated_at datetime(6),
        updated_at datetime(6),
        host_phone varchar(20),
        travel_mode varchar(20),
        updated_by varchar(100),
        faculty_host varchar(150),
        pickup_by varchar(150),
        pickup_point varchar(200),
        stay_at varchar(200),
        travel_details varchar(200),
        dietary_notes varchar(300),
        equipment varchar(500),
        notes text,
        team_members text,
        checklist longtext,
        primary key (id)
    ) engine=InnoDB;

create table interview_panels (
        id bigint not null auto_increment,
        opportunity_id bigint not null,
        starts_at datetime(6),
        venue_id bigint,
        round varchar(20) not null check (round in ('REGISTERED','SHORTLISTED','TEST','TECHNICAL_INTERVIEW','HR_INTERVIEW','SELECTED','REJECTED','WAITLISTED','JOINED')),
        name varchar(60) not null,
        faculty_coordinator varchar(150),
        notes varchar(500),
        volunteers varchar(500),
        interviewers varchar(1000),
        primary key (id)
    ) engine=InnoDB;

create table venue_bookings (
        created_at datetime(6),
        ends_at datetime(6) not null,
        id bigint not null auto_increment,
        opportunity_id bigint not null,
        starts_at datetime(6) not null,
        venue_id bigint not null,
        created_by varchar(100),
        purpose varchar(150) not null,
        notes varchar(500),
        primary key (id)
    ) engine=InnoDB;

create table venues (
        active bit not null,
        capacity integer not null,
        computers integer not null,
        id bigint not null auto_increment,
        kind varchar(20) not null,
        college varchar(50),
        building varchar(100),
        name varchar(100) not null,
        notes varchar(500),
        primary key (id)
    ) engine=InnoDB;

alter table drive_visits 
       add constraint uk_drive_visit_opp unique (opportunity_id);

create index idx_panel_opp 
       on interview_panels (opportunity_id);

create index idx_venue_booking_venue 
       on venue_bookings (venue_id, starts_at);

create index idx_venue_booking_opp 
       on venue_bookings (opportunity_id);

alter table applications add column panel_id bigint;
