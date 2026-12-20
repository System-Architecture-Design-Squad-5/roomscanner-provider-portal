CREATE TABLE branch (
    branch_id      uuid          PRIMARY KEY,
    provider_id    uuid          NOT NULL,
    branch_name    varchar(150)  NOT NULL,
    description    varchar(2000),
    address_line   varchar(255)  NOT NULL,
    city           varchar(100)  NOT NULL,
    country        char(2)       NOT NULL CHECK (country IN ('VN', 'SG')),
    time_zone      varchar(40)   NOT NULL,
    branch_phone   varchar(16),
    check_in_time  time,
    check_out_time time,
    archived       boolean       NOT NULL DEFAULT false
);
CREATE INDEX idx_branch_provider ON branch (provider_id);

CREATE TABLE branch_image (
    image_id   uuid         PRIMARY KEY,
    branch_id  uuid         NOT NULL REFERENCES branch (branch_id),
    url        varchar(500) NOT NULL,
    sort_order int          NOT NULL
);
