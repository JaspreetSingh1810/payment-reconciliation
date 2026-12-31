CREATE TABLE payments (
  merchant_reference text PRIMARY KEY,          -- the POS order id
  store_id           text NOT NULL,
  psp_reference      text NOT NULL,              -- PSP id of the authorisation
  amount_minor       bigint NOT NULL,
  currency           text NOT NULL,
  status             text NOT NULL,              -- AUTHORISED, CAPTURED, REFUNDED, CHARGEBACK, CANCELLED
  captured_at        timestamptz,
  updated_at         timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE psp_notifications (
  id                 bigserial PRIMARY KEY,
  psp_reference      text NOT NULL,
  original_reference text,
  merchant_reference text NOT NULL,
  event_code         text NOT NULL,              -- AUTHORISATION, CAPTURE, REFUND, CANCELLATION, CHARGEBACK
  success            boolean NOT NULL,
  amount_minor       bigint NOT NULL,
  currency           text NOT NULL,
  reason             text,
  event_date         timestamptz NOT NULL,
  received_at        timestamptz NOT NULL DEFAULT now(),
  UNIQUE (psp_reference, event_code)             -- PSPs resend webhooks: this makes processing idempotent
);

CREATE TABLE settlement_lines (
  id                 bigserial PRIMARY KEY,
  batch_date         date NOT NULL,
  merchant_reference text NOT NULL,
  psp_reference      text NOT NULL,
  record_type        text NOT NULL,              -- Settled, Refunded, Chargeback
  gross_minor        bigint NOT NULL,
  fee_minor          bigint NOT NULL,
  currency           text NOT NULL
);

CREATE TABLE recon_exceptions (
  id                 bigserial PRIMARY KEY,
  batch_date         date NOT NULL,
  exception_type     text NOT NULL,              -- STATUS_MISMATCH, DUPLICATE_CAPTURE, AMOUNT_MISMATCH, MISSING_IN_SETTLEMENT, MISSING_IN_LEDGER
  merchant_reference text NOT NULL,
  details            text NOT NULL,
  status             text NOT NULL,              -- OPEN, PROPOSED, RESOLVED, REJECTED
  created_at         timestamptz NOT NULL DEFAULT now(),
  version            bigint NOT NULL DEFAULT 0,
  UNIQUE (batch_date, exception_type, merchant_reference)
);

CREATE TABLE proposed_actions (
  id                     bigserial PRIMARY KEY,
  exception_id           bigint NOT NULL REFERENCES recon_exceptions,
  action_type            text NOT NULL,
  corrected_amount_minor bigint,
  root_cause             text NOT NULL,
  explanation            text NOT NULL,
  draft_note             text NOT NULL,
  rule_name              text NOT NULL,          -- the resolution rule that produced it
  status                 text NOT NULL DEFAULT 'PENDING_APPROVAL',
  decided_by             text,
  decided_at             timestamptz,
  decision_note          text,
  created_at             timestamptz NOT NULL DEFAULT now(),
  version                bigint NOT NULL DEFAULT 0
);
-- at most one action waiting for approval per exception
CREATE UNIQUE INDEX one_pending_action ON proposed_actions (exception_id) WHERE status = 'PENDING_APPROVAL';

CREATE TABLE finance_tasks (
  id                 bigserial PRIMARY KEY,
  exception_id       bigint NOT NULL REFERENCES recon_exceptions,
  task_type          text NOT NULL,              -- REFUND_REQUEST, DISPUTE_RESPONSE, ESCALATION
  merchant_reference text NOT NULL,
  note               text NOT NULL,
  status             text NOT NULL DEFAULT 'OPEN',
  created_at         timestamptz NOT NULL DEFAULT now()
);
