-- Card Management System: initial schema (MySQL 8)

CREATE TABLE staff_account (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name        VARCHAR(100) NOT NULL,
    email            VARCHAR(150) NOT NULL,
    password_hash    VARCHAR(255) NOT NULL,
    role             ENUM('SUPPORT_AGENT','CARDS_TEAM','FRAUD_MANAGER',
                          'OPERATIONS_MANAGER','SYSTEM_ADMIN') NOT NULL,
    status           ENUM('ACTIVE','DISABLED','LOCKED') NOT NULL DEFAULT 'ACTIVE',
    failed_attempts  INT NOT NULL DEFAULT 0,
    first_failed_at  DATETIME NULL,
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_staff_email UNIQUE (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE customer (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    cpr           CHAR(9)       NOT NULL,
    full_name     VARCHAR(100)  NOT NULL,
    date_of_birth DATE          NOT NULL,
    address       VARCHAR(255)  NOT NULL,
    email         VARCHAR(150)  NOT NULL,
    mobile        VARCHAR(20)   NOT NULL,
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_customer_cpr UNIQUE (cpr)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE wallet (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT         NOT NULL,
    wallet_ref  VARCHAR(30)    NOT NULL,
    balance     DECIMAL(12,3)  NOT NULL DEFAULT 0.000,
    created_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_wallet_ref UNIQUE (wallet_ref),
    CONSTRAINT fk_wallet_customer FOREIGN KEY (customer_id)
        REFERENCES customer (id) ON DELETE RESTRICT,
    CONSTRAINT ck_wallet_balance CHECK (balance >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE card (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id      BIGINT        NOT NULL,
    wallet_id        BIGINT        NOT NULL,
    last4            CHAR(4)       NOT NULL,
    card_type        ENUM('PHYSICAL','VIRTUAL') NOT NULL,
    status           ENUM('ACTIVE','FROZEN','BLOCKED_PIN','BLOCKED_FRAUD',
                          'CLOSED','REPLACED') NOT NULL DEFAULT 'ACTIVE',
    daily_atm_limit  DECIMAL(12,3) NOT NULL DEFAULT 1500.000,
    expiry_date      DATE          NOT NULL,
    replaced_by_id   BIGINT        NULL,
    created_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_card_customer FOREIGN KEY (customer_id)
        REFERENCES customer (id) ON DELETE RESTRICT,
    CONSTRAINT fk_card_wallet FOREIGN KEY (wallet_id)
        REFERENCES wallet (id) ON DELETE RESTRICT,
    CONSTRAINT fk_card_replaced FOREIGN KEY (replaced_by_id)
        REFERENCES card (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE card_transaction (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    card_id        BIGINT        NOT NULL,
    tx_reference   VARCHAR(30)   NOT NULL,
    tx_type        ENUM('ATM_WITHDRAWAL','PURCHASE','REFUND','FEE','TOP_UP') NOT NULL,
    amount         DECIMAL(12,3) NOT NULL,
    status         ENUM('HOLD','SUCCESSFUL','DECLINED','REFUNDED') NOT NULL,
    merchant       VARCHAR(100)  NULL,
    terminal_id    VARCHAR(30)   NULL,
    related_tx_id  BIGINT        NULL,
    occurred_at    DATETIME(3)   NOT NULL,
    created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_tx_reference UNIQUE (tx_reference),
    CONSTRAINT fk_tx_card FOREIGN KEY (card_id)
        REFERENCES card (id) ON DELETE RESTRICT,
    CONSTRAINT fk_tx_related FOREIGN KEY (related_tx_id)
        REFERENCES card_transaction (id) ON DELETE RESTRICT,
    CONSTRAINT ck_tx_amount CHECK (amount > 0),
    INDEX idx_tx_card_time (card_id, occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE held_payment (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    transaction_id   BIGINT       NOT NULL,
    status           ENUM('HOLD','RELEASED','REFUNDED') NOT NULL DEFAULT 'HOLD',
    held_at          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    release_due_at   DATETIME     NOT NULL,
    released_at      DATETIME     NULL,
    refund_tx_id     BIGINT       NULL,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_held_transaction UNIQUE (transaction_id),
    CONSTRAINT uq_held_refund UNIQUE (refund_tx_id),
    CONSTRAINT fk_held_transaction FOREIGN KEY (transaction_id)
        REFERENCES card_transaction (id) ON DELETE RESTRICT,
    CONSTRAINT fk_held_refund FOREIGN KEY (refund_tx_id)
        REFERENCES card_transaction (id) ON DELETE RESTRICT,
    INDEX idx_held_status_due (status, release_due_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE pin_attempt (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    card_id       BIGINT      NOT NULL,
    is_correct    BOOLEAN     NOT NULL,
    attempted_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT fk_pin_card FOREIGN KEY (card_id)
        REFERENCES card (id) ON DELETE RESTRICT,
    INDEX idx_pin_card_time (card_id, attempted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE chat_session (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    chat_number   VARCHAR(30)  NOT NULL,
    customer_id   BIGINT       NULL,
    typed_name    VARCHAR(100) NOT NULL,
    typed_cpr     CHAR(9)      NOT NULL,
    typed_phone   VARCHAR(20)  NOT NULL,
    topic         VARCHAR(60)  NULL,
    record_found  BOOLEAN      NOT NULL DEFAULT FALSE,
    status        ENUM('WAITING','ACTIVE','ENDED') NOT NULL DEFAULT 'WAITING',
    agent_id      BIGINT       NULL,
    started_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    accepted_at   DATETIME     NULL,
    ended_at      DATETIME     NULL,
    CONSTRAINT uq_chat_number UNIQUE (chat_number),
    CONSTRAINT fk_chat_customer FOREIGN KEY (customer_id)
        REFERENCES customer (id) ON DELETE RESTRICT,
    CONSTRAINT fk_chat_agent FOREIGN KEY (agent_id)
        REFERENCES staff_account (id) ON DELETE RESTRICT,
    INDEX idx_chat_queue (status, started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE chat_message (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    chat_id     BIGINT       NOT NULL,
    sender      ENUM('CUSTOMER','AGENT','SYSTEM') NOT NULL,
    agent_id    BIGINT       NULL,
    body        TEXT         NOT NULL,
    sent_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT fk_msg_chat FOREIGN KEY (chat_id)
        REFERENCES chat_session (id) ON DELETE RESTRICT,
    CONSTRAINT fk_msg_agent FOREIGN KEY (agent_id)
        REFERENCES staff_account (id) ON DELETE RESTRICT,
    INDEX idx_msg_chat_time (chat_id, sent_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE verification_check (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    chat_id     BIGINT      NOT NULL,
    agent_id    BIGINT      NOT NULL,
    field_name  ENUM('DATE_OF_BIRTH','ADDRESS','EMAIL','LAST_TRANSACTION','MOBILE') NOT NULL,
    result      ENUM('MATCH','NO_MATCH') NOT NULL,
    checked_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_verif_chat_field UNIQUE (chat_id, field_name),
    CONSTRAINT fk_verif_chat FOREIGN KEY (chat_id)
        REFERENCES chat_session (id) ON DELETE RESTRICT,
    CONSTRAINT fk_verif_agent FOREIGN KEY (agent_id)
        REFERENCES staff_account (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE request (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_no      VARCHAR(20)  NOT NULL,
    request_type    ENUM('UNBLOCK','CLOSE_REPLACE','REFUND') NOT NULL,
    card_id         BIGINT       NOT NULL,
    customer_id     BIGINT       NOT NULL,
    chat_id         BIGINT       NOT NULL,
    held_payment_id BIGINT       NULL,
    owner_team      ENUM('CARDS_TEAM','FRAUD_MANAGER') NOT NULL,
    status          ENUM('PENDING','IN_REVIEW','WAITING_FOR_BALANCE','EXECUTED','REJECTED')
                    NOT NULL DEFAULT 'PENDING',
    reason          TEXT         NOT NULL,
    created_by      BIGINT       NOT NULL,
    decided_by      BIGINT       NULL,
    decision_reason TEXT         NULL,
    decided_at      DATETIME     NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    open_flag       TINYINT GENERATED ALWAYS AS
                    (IF(status IN ('PENDING','IN_REVIEW','WAITING_FOR_BALANCE'), 1, NULL)) STORED,
    CONSTRAINT uq_request_no UNIQUE (request_no),
    CONSTRAINT uq_one_open_request UNIQUE (card_id, request_type, open_flag),
    CONSTRAINT ck_not_self_approve CHECK (decided_by IS NULL OR decided_by <> created_by),
    CONSTRAINT fk_req_card FOREIGN KEY (card_id) REFERENCES card (id) ON DELETE RESTRICT,
    CONSTRAINT fk_req_customer FOREIGN KEY (customer_id) REFERENCES customer (id) ON DELETE RESTRICT,
    CONSTRAINT fk_req_chat FOREIGN KEY (chat_id) REFERENCES chat_session (id) ON DELETE RESTRICT,
    CONSTRAINT fk_req_held FOREIGN KEY (held_payment_id) REFERENCES held_payment (id) ON DELETE RESTRICT,
    CONSTRAINT fk_req_created FOREIGN KEY (created_by) REFERENCES staff_account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_req_decided FOREIGN KEY (decided_by) REFERENCES staff_account (id) ON DELETE RESTRICT,
    INDEX idx_req_team_status (owner_team, status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE request_status_history (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id  BIGINT      NOT NULL,
    old_status  ENUM('PENDING','IN_REVIEW','WAITING_FOR_BALANCE','EXECUTED','REJECTED') NULL,
    new_status  ENUM('PENDING','IN_REVIEW','WAITING_FOR_BALANCE','EXECUTED','REJECTED') NOT NULL,
    changed_by  BIGINT      NOT NULL,
    note        VARCHAR(255) NULL,
    changed_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT fk_hist_request FOREIGN KEY (request_id)
        REFERENCES request (id) ON DELETE RESTRICT,
    CONSTRAINT fk_hist_staff FOREIGN KEY (changed_by)
        REFERENCES staff_account (id) ON DELETE RESTRICT,
    INDEX idx_hist_request_time (request_id, changed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE chat_document (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    chat_id       BIGINT       NOT NULL,
    request_id    BIGINT       NULL,
    doc_type      ENUM('CPR','PASSPORT','OTHER') NOT NULL,
    file_name     VARCHAR(150) NOT NULL,
    mime_type     ENUM('image/jpeg','image/png','application/pdf') NOT NULL,
    size_bytes    INT          NOT NULL,
    storage_path  VARCHAR(255) NOT NULL,
    encryption_iv VARBINARY(16) NOT NULL,
    uploaded_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_doc_storage UNIQUE (storage_path),
    CONSTRAINT ck_doc_size CHECK (size_bytes > 0 AND size_bytes <= 10485760),
    CONSTRAINT fk_doc_chat FOREIGN KEY (chat_id)
        REFERENCES chat_session (id) ON DELETE RESTRICT,
    CONSTRAINT fk_doc_request FOREIGN KEY (request_id)
        REFERENCES request (id) ON DELETE RESTRICT,
    INDEX idx_doc_request (request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE block_event (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    card_id          BIGINT        NOT NULL,
    rule_code        ENUM('R1','R2','R3') NOT NULL,
    reason_category  ENUM('WRONG_PIN','UNUSUAL_WITHDRAWAL_PATTERN') NOT NULL,
    routed_to        ENUM('CARDS_TEAM','FRAUD_MANAGER') NOT NULL,
    trigger_tx_id    BIGINT        NULL,
    attempt_count    INT           NOT NULL,
    total_amount     DECIMAL(12,3) NULL,
    window_minutes   INT           NOT NULL,
    blocked_at       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT ck_block_routing CHECK (
        (rule_code = 'R1' AND routed_to = 'CARDS_TEAM')
        OR (rule_code IN ('R2','R3') AND routed_to = 'FRAUD_MANAGER')),
    CONSTRAINT fk_block_card FOREIGN KEY (card_id)
        REFERENCES card (id) ON DELETE RESTRICT,
    CONSTRAINT fk_block_tx FOREIGN KEY (trigger_tx_id)
        REFERENCES card_transaction (id) ON DELETE RESTRICT,
    INDEX idx_block_card_time (card_id, blocked_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE access_request (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    staff_id      BIGINT       NOT NULL,
    request_type  ENUM('FORGOT_PASSWORD','ACCOUNT_LOCKED') NOT NULL,
    status        ENUM('PENDING','APPROVED','REJECTED') NOT NULL DEFAULT 'PENDING',
    decided_by    BIGINT       NULL,
    admin_note    VARCHAR(255) NULL,
    requested_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_at    DATETIME     NULL,
    pending_flag  TINYINT GENERATED ALWAYS AS (IF(status = 'PENDING', 1, NULL)) STORED,
    CONSTRAINT uq_one_pending_access UNIQUE (staff_id, request_type, pending_flag),
    CONSTRAINT ck_access_not_self CHECK (decided_by IS NULL OR decided_by <> staff_id),
    CONSTRAINT fk_access_staff FOREIGN KEY (staff_id)
        REFERENCES staff_account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_access_decider FOREIGN KEY (decided_by)
        REFERENCES staff_account (id) ON DELETE RESTRICT,
    INDEX idx_access_status (status, requested_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE email_token (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    staff_id    BIGINT       NOT NULL,
    token_type  ENUM('INVITE','RESET') NOT NULL,
    token_hash  CHAR(64)     NOT NULL,
    expires_at  DATETIME     NOT NULL,
    used_at     DATETIME     NULL,
    created_by  BIGINT       NOT NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_token_expiry CHECK (expires_at > created_at),
    CONSTRAINT fk_token_staff FOREIGN KEY (staff_id)
        REFERENCES staff_account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_token_creator FOREIGN KEY (created_by)
        REFERENCES staff_account (id) ON DELETE RESTRICT,
    INDEX idx_token_staff (staff_id, token_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE rule_setting (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    rule_code      ENUM('R1','R2','R3') NOT NULL,
    is_active      BOOLEAN       NOT NULL DEFAULT TRUE,
    attempt_limit  INT           NOT NULL,
    window_minutes INT           NOT NULL,
    amount_percent DECIMAL(5,2)  NULL,
    updated_by     BIGINT        NULL,
    updated_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
                                  ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_rule_code UNIQUE (rule_code),
    CONSTRAINT ck_rule_limit CHECK (attempt_limit > 0 AND window_minutes > 0),
    CONSTRAINT ck_rule_percent CHECK (amount_percent IS NULL
                                      OR (amount_percent > 0 AND amount_percent <= 100)),
    CONSTRAINT fk_rule_updater FOREIGN KEY (updated_by)
        REFERENCES staff_account (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE app_setting (
    setting_key    VARCHAR(60)  NOT NULL PRIMARY KEY,
    setting_value  VARCHAR(100) NOT NULL,
    description    VARCHAR(255) NOT NULL,
    updated_by     BIGINT       NULL,
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
                                 ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_setting_updater FOREIGN KEY (updated_by)
        REFERENCES staff_account (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE notification (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    recipient_id   BIGINT       NOT NULL,
    notif_type     ENUM('REQUEST_CREATED','REQUEST_DECIDED','REQUEST_OVERDUE',
                        'ACCOUNT_LOCKED','ACCESS_REQUEST','CHAT_WAITING',
                        'REPEATED_CONTACT') NOT NULL,
    message        VARCHAR(255) NOT NULL,
    request_id     BIGINT       NULL,
    chat_id        BIGINT       NULL,
    is_read        BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read_at        DATETIME     NULL,
    CONSTRAINT fk_notif_recipient FOREIGN KEY (recipient_id)
        REFERENCES staff_account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notif_request FOREIGN KEY (request_id)
        REFERENCES request (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notif_chat FOREIGN KEY (chat_id)
        REFERENCES chat_session (id) ON DELETE RESTRICT,
    INDEX idx_notif_user (recipient_id, is_read, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE chat_rating (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    chat_id    BIGINT       NOT NULL,
    stars      TINYINT      NOT NULL,
    comment    VARCHAR(500) NULL,
    rated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_rating_chat UNIQUE (chat_id),
    CONSTRAINT ck_rating_stars CHECK (stars BETWEEN 1 AND 5),
    CONSTRAINT fk_rating_chat FOREIGN KEY (chat_id)
        REFERENCES chat_session (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE audit_log (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    staff_id     BIGINT       NULL,
    staff_role   ENUM('SUPPORT_AGENT','CARDS_TEAM','FRAUD_MANAGER',
                      'OPERATIONS_MANAGER','SYSTEM_ADMIN','SYSTEM') NOT NULL,
    action       VARCHAR(40)  NOT NULL,
    customer_id  BIGINT       NULL,
    card_id      BIGINT       NULL,
    request_id   BIGINT       NULL,
    chat_id      BIGINT       NULL,
    details      VARCHAR(500) NULL,
    device       VARCHAR(100) NULL,
    ip_address   VARCHAR(45)  NULL,
    created_at   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT fk_audit_staff    FOREIGN KEY (staff_id)    REFERENCES staff_account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_audit_customer FOREIGN KEY (customer_id) REFERENCES customer (id)      ON DELETE RESTRICT,
    CONSTRAINT fk_audit_card     FOREIGN KEY (card_id)     REFERENCES card (id)          ON DELETE RESTRICT,
    CONSTRAINT fk_audit_request  FOREIGN KEY (request_id)  REFERENCES request (id)       ON DELETE RESTRICT,
    CONSTRAINT fk_audit_chat     FOREIGN KEY (chat_id)     REFERENCES chat_session (id)  ON DELETE RESTRICT,
    INDEX idx_audit_time (created_at),
    INDEX idx_audit_staff (staff_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
