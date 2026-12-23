CREATE TABLE rider_capacity (
  rider_id CHAR(36) PRIMARY KEY,
  capacity INT NOT NULL,
  active_load INT NOT NULL DEFAULT 0,
  CONSTRAINT ck_load CHECK (active_load >= 0 AND active_load <= capacity)
);
CREATE TABLE dispatch_order (
  order_id CHAR(36) PRIMARY KEY,
  state VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  assigned_rider_id CHAR(36) NULL,
  version BIGINT NOT NULL DEFAULT 0
);
CREATE TABLE dispatch_offer (
  offer_id CHAR(36) PRIMARY KEY,
  order_id CHAR(36) NOT NULL,
  rider_id CHAR(36) NOT NULL,
  state VARCHAR(16) NOT NULL DEFAULT 'OFFERED',
  expires_at TIMESTAMP(6) NOT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  active_order_id CHAR(36) GENERATED ALWAYS AS (IF(state = 'OFFERED', order_id, NULL)) STORED,
  UNIQUE KEY uq_one_live_offer (active_order_id),
  UNIQUE KEY uq_order_rider (order_id, rider_id),
  KEY ix_rider_state (rider_id, state),
  KEY ix_expiry (state, expires_at),
  FOREIGN KEY (order_id) REFERENCES dispatch_order (order_id),
  FOREIGN KEY (rider_id) REFERENCES rider_capacity (rider_id)
);
CREATE TABLE inbox_event (
  event_id CHAR(36) PRIMARY KEY,
  received_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);
CREATE TABLE outbox_event (
  event_id CHAR(36) PRIMARY KEY,
  aggregate_id CHAR(36) NOT NULL,
  type VARCHAR(64) NOT NULL,
  payload JSON NOT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  published_at TIMESTAMP(6) NULL,
  KEY ix_unpublished (published_at, created_at)
);
