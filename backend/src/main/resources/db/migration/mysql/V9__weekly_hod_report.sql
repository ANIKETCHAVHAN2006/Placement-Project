-- Weekly report for heads of department (change 11)

create table hod_contacts (
        active bit not null,
        id bigint not null auto_increment,
        college varchar(50),
        department varchar(100) not null,
        name varchar(150),
        email varchar(200) not null,
        primary key (id)
    ) engine=InnoDB;

create table weekly_report_log (
        manual bit not null,
        ok bit not null,
        week_start date not null,
        contact_id bigint,
        id bigint not null auto_increment,
        sent_at datetime(6),
        department varchar(100),
        email varchar(200),
        error varchar(300),
        primary key (id)
    ) engine=InnoDB;

create index idx_weekly_report_week 
       on weekly_report_log (week_start, contact_id);
