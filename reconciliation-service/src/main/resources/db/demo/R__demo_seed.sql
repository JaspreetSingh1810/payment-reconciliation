-- Demo ledger, PSP events and settlement batch. "Yesterday" is current_date - 1, so it works on any day.
-- Only loaded in the demo profile.

INSERT INTO payments (merchant_reference, store_id, psp_reference, amount_minor, currency, status, captured_at) VALUES
 ('ORD-1001', 'BLR-012', 'PSP-1001', 129900, 'INR', 'CAPTURED', (current_date - 1) + time '11:05'),
 ('ORD-1002', 'BLR-012', 'PSP-1002', 259900, 'INR', 'CAPTURED', (current_date - 1) + time '11:40'),
 ('ORD-1003', 'DEL-004', 'PSP-1003', 89900,  'INR', 'CAPTURED', (current_date - 1) + time '12:01'),
 ('ORD-1004', 'DEL-004', 'PSP-1004', 349900, 'INR', 'CAPTURED', (current_date - 1) + time '23:58'),
 ('ORD-1005', 'MUM-021', 'PSP-1005', 549900, 'INR', 'CAPTURED', (current_date - 1) + time '14:10'),
 ('ORD-1006', 'MUM-021', 'PSP-1006', 199900, 'INR', 'CAPTURED', (current_date - 1) + time '16:30');

INSERT INTO psp_notifications (psp_reference, original_reference, merchant_reference, event_code, success,
                               amount_minor, currency, reason, event_date) VALUES
 ('PSP-1001',  NULL,       'ORD-1001', 'AUTHORISATION', true, 129900, 'INR', NULL, (current_date - 1) + time '11:04'),
 ('PSP-1001C', 'PSP-1001', 'ORD-1001', 'CAPTURE',       true, 129900, 'INR', NULL, (current_date - 1) + time '11:05'),
 ('PSP-1002',  NULL,       'ORD-1002', 'AUTHORISATION', true, 259900, 'INR', NULL, (current_date - 1) + time '11:39'),
 ('PSP-1002C', 'PSP-1002', 'ORD-1002', 'CAPTURE',       true, 259900, 'INR', NULL, (current_date - 1) + time '11:40'),
 ('PSP-1002R', 'PSP-1002', 'ORD-1002', 'REFUND',        true, 259900, 'INR', NULL, (current_date - 1) + time '15:20'),
 ('PSP-1003',  NULL,       'ORD-1003', 'AUTHORISATION', true, 89900,  'INR', NULL, (current_date - 1) + time '12:00:30'),
 ('PSP-1003C', 'PSP-1003', 'ORD-1003', 'CAPTURE',       true, 89900,  'INR', NULL, (current_date - 1) + time '12:01:05'),
 ('PSP-1003D', 'PSP-1003', 'ORD-1003', 'CAPTURE',       true, 89900,  'INR', NULL, (current_date - 1) + time '12:01:41'),
 ('PSP-1004',  NULL,       'ORD-1004', 'AUTHORISATION', true, 349900, 'INR', NULL, (current_date - 1) + time '23:57'),
 ('PSP-1004C', 'PSP-1004', 'ORD-1004', 'CAPTURE',       true, 349900, 'INR', NULL, (current_date - 1) + time '23:58'),
 ('PSP-1005',  NULL,       'ORD-1005', 'AUTHORISATION', true, 549900, 'INR', NULL, (current_date - 1) + time '14:09'),
 ('PSP-1005C', 'PSP-1005', 'ORD-1005', 'CAPTURE',       true, 499900, 'INR', NULL, (current_date - 1) + time '14:10'),
 ('PSP-1006',  NULL,       'ORD-1006', 'AUTHORISATION', true, 199900, 'INR', NULL, (current_date - 1) + time '16:29'),
 ('PSP-1006C', 'PSP-1006', 'ORD-1006', 'CAPTURE',       true, 199900, 'INR', NULL, (current_date - 1) + time '16:30'),
 ('PSP-1006X', 'PSP-1006', 'ORD-1006', 'CHARGEBACK',    true, 199900, 'INR',
  'Cardholder does not recognise the transaction', (current_date - 1) + time '21:15');

INSERT INTO settlement_lines (batch_date, merchant_reference, psp_reference, record_type, gross_minor, fee_minor, currency) VALUES
 (current_date - 1, 'ORD-1001', 'PSP-1001C', 'Settled',    129900,  2338, 'INR'),
 (current_date - 1, 'ORD-1002', 'PSP-1002C', 'Settled',    259900,  4678, 'INR'),
 (current_date - 1, 'ORD-1002', 'PSP-1002R', 'Refunded',  -259900,     0, 'INR'),
 (current_date - 1, 'ORD-1003', 'PSP-1003C', 'Settled',     89900,  1618, 'INR'),
 (current_date - 1, 'ORD-1003', 'PSP-1003D', 'Settled',     89900,  1618, 'INR'),
 (current_date - 1, 'ORD-1005', 'PSP-1005C', 'Settled',    499900,  8998, 'INR'),
 (current_date - 1, 'ORD-1006', 'PSP-1006C', 'Settled',    199900,  3598, 'INR'),
 (current_date - 1, 'ORD-1006', 'PSP-1006X', 'Chargeback', -199900, 1500, 'INR'),
 (current_date,     'ORD-1004', 'PSP-1004C', 'Settled',    349900,  6298, 'INR');
