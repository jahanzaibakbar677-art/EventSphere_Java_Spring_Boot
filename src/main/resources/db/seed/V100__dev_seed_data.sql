-- =====================================================================
-- DEVELOPMENT-ONLY demo data (loaded only with the 'dev' profile).
-- All people, companies and contact details are fictitious.
-- Demo passwords: Admin@12345 / Organizer@12345 / Customer@12345
-- Dates are relative to the time the migration runs so events stay in the future.
-- =====================================================================

INSERT INTO users (id, email, password_hash, full_name, status, created_at, updated_at) VALUES
  ('00000000-0000-0000-0010-000000000001', 'admin@eventsphere.dev', '$2a$10$7Q.wyogSGHKV11nuaZ9wVeCgoFNalx5Qx4TUNxIWJbD.ca9QgKsem', 'Ada Admin', 'ACTIVE', now(), now()),
  ('00000000-0000-0000-0010-000000000002', 'organizer@eventsphere.dev', '$2a$10$.epTx75.MhUv2L9rUf.PzeilDLPjTKxvD3/.pJ9C.N9RKEteJXPoa', 'Omar Organizer', 'ACTIVE', now(), now()),
  ('00000000-0000-0000-0010-000000000003', 'techwave@eventsphere.dev', '$2a$10$.epTx75.MhUv2L9rUf.PzeilDLPjTKxvD3/.pJ9C.N9RKEteJXPoa', 'Tara Waveson', 'ACTIVE', now(), now()),
  ('00000000-0000-0000-0010-000000000004', 'arena@eventsphere.dev', '$2a$10$.epTx75.MhUv2L9rUf.PzeilDLPjTKxvD3/.pJ9C.N9RKEteJXPoa', 'Arif Fieldman', 'ACTIVE', now(), now()),
  ('00000000-0000-0000-0010-000000000005', 'customer@eventsphere.dev', '$2a$10$9foe9jYgKAsTP8VfqBk4/uVrhhGJyHlYItsa7.5kXRZSbikQgwB.G', 'Casey Customer', 'ACTIVE', now(), now()),
  ('00000000-0000-0000-0010-000000000006', 'sara.demo@eventsphere.dev', '$2a$10$9foe9jYgKAsTP8VfqBk4/uVrhhGJyHlYItsa7.5kXRZSbikQgwB.G', 'Sara Demo', 'ACTIVE', now(), now()),
  ('00000000-0000-0000-0010-000000000007', 'liam.demo@eventsphere.dev', '$2a$10$9foe9jYgKAsTP8VfqBk4/uVrhhGJyHlYItsa7.5kXRZSbikQgwB.G', 'Liam Example', 'ACTIVE', now(), now());

INSERT INTO user_roles (user_id, role_id) VALUES
  ('00000000-0000-0000-0010-000000000001', '00000000-0000-0000-0000-000000000001'),
  ('00000000-0000-0000-0010-000000000002', '00000000-0000-0000-0000-000000000002'),
  ('00000000-0000-0000-0010-000000000002', '00000000-0000-0000-0000-000000000003'),
  ('00000000-0000-0000-0010-000000000003', '00000000-0000-0000-0000-000000000002'),
  ('00000000-0000-0000-0010-000000000003', '00000000-0000-0000-0000-000000000003'),
  ('00000000-0000-0000-0010-000000000004', '00000000-0000-0000-0000-000000000002'),
  ('00000000-0000-0000-0010-000000000004', '00000000-0000-0000-0000-000000000003'),
  ('00000000-0000-0000-0010-000000000005', '00000000-0000-0000-0000-000000000003'),
  ('00000000-0000-0000-0010-000000000006', '00000000-0000-0000-0000-000000000003'),
  ('00000000-0000-0000-0010-000000000007', '00000000-0000-0000-0000-000000000003');

INSERT INTO organizers (id, user_id, business_name, business_email, description, verification_status, active, verified_at, created_at, updated_at) VALUES
  ('00000000-0000-0000-0020-000000000001', '00000000-0000-0000-0010-000000000002', 'Pulse Live Entertainment', 'bookings@pulselive.example', 'Concerts and festivals across the region', 'VERIFIED', TRUE, now(), now(), now()),
  ('00000000-0000-0000-0020-000000000002', '00000000-0000-0000-0010-000000000003', 'TechWave Events', 'hello@techwave.example', 'Technology conferences and developer workshops', 'VERIFIED', TRUE, now(), now(), now()),
  ('00000000-0000-0000-0020-000000000003', '00000000-0000-0000-0010-000000000004', 'Arena Sports Group', 'tickets@arenasports.example', 'Professional sports and business summits', 'VERIFIED', TRUE, now(), now(), now());

INSERT INTO venues (id, name, address_line, city, country, capacity, facilities, active, created_at, updated_at) VALUES
  ('00000000-0000-0000-0030-000000000001', 'Harbor Arena', '1 Waterfront Avenue', 'Karachi', 'Pakistan', 12000, 'Parking, food court, wheelchair access', TRUE, now(), now()),
  ('00000000-0000-0000-0030-000000000002', 'Expo Convention Centre', '45 Exhibition Road', 'Lahore', 'Pakistan', 5000, 'Wi-Fi, breakout rooms, AV equipment', TRUE, now(), now()),
  ('00000000-0000-0000-0030-000000000003', 'Skyline Hall', '200 Central Boulevard', 'Dubai', 'United Arab Emirates', 1500, 'Stage lighting, VIP lounge', TRUE, now(), now()),
  ('00000000-0000-0000-0030-000000000004', 'Innovation Hub', '8 Silicon Street', 'Islamabad', 'Pakistan', 400, 'Workstations, projectors, high-speed Wi-Fi', TRUE, now(), now()),
  ('00000000-0000-0000-0030-000000000005', 'Riverside Park Grounds', 'Riverside Drive', 'London', 'United Kingdom', 20000, 'Open-air stages, camping, first aid', TRUE, now(), now());

INSERT INTO events (id, organizer_id, category_id, venue_id, title, description, starts_at, ends_at, booking_opens_at, booking_closes_at, status, publication_status, capacity, currency, published_at, cancelled_at, created_at, updated_at) VALUES
  ('00000000-0000-0000-0040-000000000001', '00000000-0000-0000-0020-000000000001', '00000000-0000-0000-0001-000000000001', '00000000-0000-0000-0030-000000000001', 'Neon Nights Live Concert', 'Demo event: Neon Nights Live Concert.', now() + interval '30 days', now() + interval '30 days 4 hours', now() - interval '1 day', now() + interval '30 days', 'SCHEDULED', 'PUBLISHED', 10000, 'USD', now(), NULL, now(), now()),
  ('00000000-0000-0000-0040-000000000002', '00000000-0000-0000-0020-000000000002', '00000000-0000-0000-0001-000000000002', '00000000-0000-0000-0030-000000000002', 'DevSummit Asia 2027', 'Demo event: DevSummit Asia 2027.', now() + interval '45 days', now() + interval '45 days 9 hours', now() - interval '1 day', now() + interval '45 days', 'SCHEDULED', 'PUBLISHED', 4000, 'USD', now(), NULL, now(), now()),
  ('00000000-0000-0000-0040-000000000003', '00000000-0000-0000-0020-000000000002', '00000000-0000-0000-0001-000000000003', '00000000-0000-0000-0030-000000000004', 'Cloud Native Hackathon', 'Demo event: Cloud Native Hackathon.', now() + interval '20 days', now() + interval '20 days 24 hours', now() - interval '1 day', now() + interval '20 days', 'SCHEDULED', 'PUBLISHED', 300, 'USD', now(), NULL, now(), now()),
  ('00000000-0000-0000-0040-000000000004', '00000000-0000-0000-0020-000000000003', '00000000-0000-0000-0001-000000000004', '00000000-0000-0000-0030-000000000001', 'Championship Cricket Final', 'Demo event: Championship Cricket Final.', now() + interval '60 days', now() + interval '60 days 8 hours', now() - interval '1 day', now() + interval '60 days', 'SCHEDULED', 'PUBLISHED', 12000, 'USD', now(), NULL, now(), now()),
  ('00000000-0000-0000-0040-000000000005', '00000000-0000-0000-0020-000000000002', '00000000-0000-0000-0001-000000000005', '00000000-0000-0000-0030-000000000004', 'Hands-on Spring Boot Workshop', 'Demo event: Hands-on Spring Boot Workshop.', now() + interval '14 days', now() + interval '14 days 6 hours', now() - interval '1 day', now() + interval '14 days', 'SCHEDULED', 'PUBLISHED', 40, 'USD', now(), NULL, now(), now()),
  ('00000000-0000-0000-0040-000000000006', '00000000-0000-0000-0020-000000000001', '00000000-0000-0000-0001-000000000006', '00000000-0000-0000-0030-000000000005', 'Summer Sound Festival', 'Demo event: Summer Sound Festival.', now() + interval '90 days', now() + interval '90 days 72 hours', now() - interval '1 day', now() + interval '90 days', 'SCHEDULED', 'PUBLISHED', 18000, 'USD', now(), NULL, now(), now()),
  ('00000000-0000-0000-0040-000000000007', '00000000-0000-0000-0020-000000000003', '00000000-0000-0000-0001-000000000007', '00000000-0000-0000-0030-000000000003', 'Regional Business Leaders Summit', 'Demo event: Regional Business Leaders Summit.', now() + interval '35 days', now() + interval '35 days 8 hours', now() - interval '1 day', now() + interval '35 days', 'SCHEDULED', 'PUBLISHED', 1200, 'USD', now(), NULL, now(), now()),
  ('00000000-0000-0000-0040-000000000008', '00000000-0000-0000-0020-000000000002', '00000000-0000-0000-0001-000000000008', '00000000-0000-0000-0030-000000000002', 'Data Science Education Day', 'Demo event: Data Science Education Day.', now() + interval '50 days', now() + interval '50 days 7 hours', now() - interval '1 day', now() + interval '50 days', 'SCHEDULED', 'DRAFT', 2000, 'USD', NULL, NULL, now(), now()),
  ('00000000-0000-0000-0040-000000000009', '00000000-0000-0000-0020-000000000001', '00000000-0000-0000-0001-000000000001', '00000000-0000-0000-0030-000000000003', 'Acoustic Evening (Cancelled)', 'Demo event: Acoustic Evening (Cancelled).', now() + interval '25 days', now() + interval '25 days 3 hours', now() - interval '1 day', now() + interval '25 days', 'CANCELLED', 'PUBLISHED', 1000, 'USD', now(), now(), now(), now());

INSERT INTO ticket_categories (id, event_id, name, price, total_quantity, remaining_quantity, max_per_customer, sales_starts_at, sales_ends_at, active, created_at, updated_at)
SELECT v.id::uuid, v.event_id::uuid, v.name, v.price, v.total, v.total, v.max_pc, e.booking_opens_at, e.booking_closes_at, TRUE, now(), now()
FROM (VALUES
  ('00000000-0000-0000-0050-000000000001', '00000000-0000-0000-0040-000000000001', 'General Admission', 35.00, 8000, 8),
  ('00000000-0000-0000-0050-000000000002', '00000000-0000-0000-0040-000000000001', 'VIP', 150.00, 2000, 4),
  ('00000000-0000-0000-0050-000000000003', '00000000-0000-0000-0040-000000000002', 'Early Bird', 99.00, 500, 2),
  ('00000000-0000-0000-0050-000000000004', '00000000-0000-0000-0040-000000000002', 'Standard', 149.00, 3000, 5),
  ('00000000-0000-0000-0050-000000000005', '00000000-0000-0000-0040-000000000002', 'Premium', 299.00, 500, 2),
  ('00000000-0000-0000-0050-000000000006', '00000000-0000-0000-0040-000000000003', 'Participant', 0.00, 250, 1),
  ('00000000-0000-0000-0050-000000000007', '00000000-0000-0000-0040-000000000003', 'Student', 0.00, 50, 1),
  ('00000000-0000-0000-0050-000000000008', '00000000-0000-0000-0040-000000000004', 'Standard', 25.00, 10000, 10),
  ('00000000-0000-0000-0050-000000000009', '00000000-0000-0000-0040-000000000004', 'Premium', 80.00, 2000, 6),
  ('00000000-0000-0000-0050-000000000010', '00000000-0000-0000-0040-000000000005', 'Standard', 120.00, 35, 2),
  ('00000000-0000-0000-0050-000000000011', '00000000-0000-0000-0040-000000000005', 'Student', 60.00, 5, 1),
  ('00000000-0000-0000-0050-000000000012', '00000000-0000-0000-0040-000000000006', 'Day Pass', 75.00, 12000, 6),
  ('00000000-0000-0000-0050-000000000013', '00000000-0000-0000-0040-000000000006', 'Weekend Pass', 180.00, 6000, 4),
  ('00000000-0000-0000-0050-000000000014', '00000000-0000-0000-0040-000000000007', 'Standard', 200.00, 1000, 3),
  ('00000000-0000-0000-0050-000000000015', '00000000-0000-0000-0040-000000000007', 'VIP', 450.00, 200, 2),
  ('00000000-0000-0000-0050-000000000016', '00000000-0000-0000-0040-000000000008', 'General Admission', 20.00, 2000, 5),
  ('00000000-0000-0000-0050-000000000017', '00000000-0000-0000-0040-000000000009', 'General Admission', 40.00, 1000, 4)
) AS v(id, event_id, name, price, total, max_pc)
JOIN events e ON e.id = v.event_id::uuid;

INSERT INTO bookings (id, reference, customer_id, event_id, status, total_amount, currency, expires_at, confirmed_at, cancelled_at, created_at, updated_at) VALUES
  ('00000000-0000-0000-0060-000000000001', 'BK-DEMO0001', '00000000-0000-0000-0010-000000000005', '00000000-0000-0000-0040-000000000001', 'CONFIRMED', 220.00, 'USD', now() - interval '1 day', now(), NULL, now(), now()),
  ('00000000-0000-0000-0060-000000000002', 'BK-DEMO0002', '00000000-0000-0000-0010-000000000005', '00000000-0000-0000-0040-000000000002', 'CONFIRMED', 149.00, 'USD', now() - interval '1 day', now(), NULL, now(), now()),
  ('00000000-0000-0000-0060-000000000003', 'BK-DEMO0003', '00000000-0000-0000-0010-000000000006', '00000000-0000-0000-0040-000000000004', 'CONFIRMED', 100.00, 'USD', now() - interval '1 day', now(), NULL, now(), now()),
  ('00000000-0000-0000-0060-000000000004', 'BK-DEMO0004', '00000000-0000-0000-0010-000000000007', '00000000-0000-0000-0040-000000000005', 'CONFIRMED', 240.00, 'USD', now() - interval '1 day', now(), NULL, now(), now()),
  ('00000000-0000-0000-0060-000000000005', 'BK-DEMO0005', '00000000-0000-0000-0010-000000000006', '00000000-0000-0000-0040-000000000006', 'PENDING', 360.00, 'USD', now() + interval '15 minutes', NULL, NULL, now(), now()),
  ('00000000-0000-0000-0060-000000000006', 'BK-DEMO0006', '00000000-0000-0000-0010-000000000007', '00000000-0000-0000-0040-000000000001', 'CANCELLED', 300.00, 'USD', now() - interval '1 day', NULL, now(), now(), now());

INSERT INTO booking_items (id, booking_id, ticket_category_id, quantity, unit_price, line_total) VALUES
  ('00000000-0000-0000-0061-000000000010', '00000000-0000-0000-0060-000000000001', '00000000-0000-0000-0050-000000000001', 2, 35.00, 70.00),
  ('00000000-0000-0000-0061-000000000011', '00000000-0000-0000-0060-000000000001', '00000000-0000-0000-0050-000000000002', 1, 150.00, 150.00),
  ('00000000-0000-0000-0061-000000000020', '00000000-0000-0000-0060-000000000002', '00000000-0000-0000-0050-000000000004', 1, 149.00, 149.00),
  ('00000000-0000-0000-0061-000000000030', '00000000-0000-0000-0060-000000000003', '00000000-0000-0000-0050-000000000008', 4, 25.00, 100.00),
  ('00000000-0000-0000-0061-000000000040', '00000000-0000-0000-0060-000000000004', '00000000-0000-0000-0050-000000000010', 2, 120.00, 240.00),
  ('00000000-0000-0000-0061-000000000050', '00000000-0000-0000-0060-000000000005', '00000000-0000-0000-0050-000000000013', 2, 180.00, 360.00),
  ('00000000-0000-0000-0061-000000000060', '00000000-0000-0000-0060-000000000006', '00000000-0000-0000-0050-000000000002', 2, 150.00, 300.00);

INSERT INTO payments (id, booking_id, reference, idempotency_key, gateway_reference, amount, currency, status, processed_at, created_at, updated_at) VALUES
  ('00000000-0000-0000-0080-000000000001', '00000000-0000-0000-0060-000000000001', 'PAY-DEMO0001', 'seed-BK-DEMO0001', 'SIM-DEMO0001', 220.00, 'USD', 'SUCCESS', now(), now(), now()),
  ('00000000-0000-0000-0080-000000000002', '00000000-0000-0000-0060-000000000002', 'PAY-DEMO0002', 'seed-BK-DEMO0002', 'SIM-DEMO0002', 149.00, 'USD', 'SUCCESS', now(), now(), now()),
  ('00000000-0000-0000-0080-000000000003', '00000000-0000-0000-0060-000000000003', 'PAY-DEMO0003', 'seed-BK-DEMO0003', 'SIM-DEMO0003', 100.00, 'USD', 'SUCCESS', now(), now(), now()),
  ('00000000-0000-0000-0080-000000000004', '00000000-0000-0000-0060-000000000004', 'PAY-DEMO0004', 'seed-BK-DEMO0004', 'SIM-DEMO0004', 240.00, 'USD', 'SUCCESS', now(), now(), now()),
  ('00000000-0000-0000-0080-000000000006', '00000000-0000-0000-0060-000000000006', 'PAY-DEMO0006', 'seed-BK-DEMO0006', 'SIM-DEMO0006', 300.00, 'USD', 'FAILED', now(), now(), now());

UPDATE payments SET failure_reason = 'Simulated card decline' WHERE status = 'FAILED';

INSERT INTO tickets (id, ticket_code, booking_id, booking_item_id, customer_id, event_id, ticket_category_id, status, issued_at) VALUES
  ('00000000-0000-0000-0070-000000000001', 'TKT-DEMO0001', '00000000-0000-0000-0060-000000000001', '00000000-0000-0000-0061-000000000010', '00000000-0000-0000-0010-000000000005', '00000000-0000-0000-0040-000000000001', '00000000-0000-0000-0050-000000000001', 'VALID', now()),
  ('00000000-0000-0000-0070-000000000002', 'TKT-DEMO0002', '00000000-0000-0000-0060-000000000001', '00000000-0000-0000-0061-000000000010', '00000000-0000-0000-0010-000000000005', '00000000-0000-0000-0040-000000000001', '00000000-0000-0000-0050-000000000001', 'VALID', now()),
  ('00000000-0000-0000-0070-000000000003', 'TKT-DEMO0003', '00000000-0000-0000-0060-000000000001', '00000000-0000-0000-0061-000000000011', '00000000-0000-0000-0010-000000000005', '00000000-0000-0000-0040-000000000001', '00000000-0000-0000-0050-000000000002', 'VALID', now()),
  ('00000000-0000-0000-0070-000000000004', 'TKT-DEMO0004', '00000000-0000-0000-0060-000000000002', '00000000-0000-0000-0061-000000000020', '00000000-0000-0000-0010-000000000005', '00000000-0000-0000-0040-000000000002', '00000000-0000-0000-0050-000000000004', 'VALID', now()),
  ('00000000-0000-0000-0070-000000000005', 'TKT-DEMO0005', '00000000-0000-0000-0060-000000000003', '00000000-0000-0000-0061-000000000030', '00000000-0000-0000-0010-000000000006', '00000000-0000-0000-0040-000000000004', '00000000-0000-0000-0050-000000000008', 'VALID', now()),
  ('00000000-0000-0000-0070-000000000006', 'TKT-DEMO0006', '00000000-0000-0000-0060-000000000003', '00000000-0000-0000-0061-000000000030', '00000000-0000-0000-0010-000000000006', '00000000-0000-0000-0040-000000000004', '00000000-0000-0000-0050-000000000008', 'VALID', now()),
  ('00000000-0000-0000-0070-000000000007', 'TKT-DEMO0007', '00000000-0000-0000-0060-000000000003', '00000000-0000-0000-0061-000000000030', '00000000-0000-0000-0010-000000000006', '00000000-0000-0000-0040-000000000004', '00000000-0000-0000-0050-000000000008', 'VALID', now()),
  ('00000000-0000-0000-0070-000000000008', 'TKT-DEMO0008', '00000000-0000-0000-0060-000000000003', '00000000-0000-0000-0061-000000000030', '00000000-0000-0000-0010-000000000006', '00000000-0000-0000-0040-000000000004', '00000000-0000-0000-0050-000000000008', 'VALID', now()),
  ('00000000-0000-0000-0070-000000000009', 'TKT-DEMO0009', '00000000-0000-0000-0060-000000000004', '00000000-0000-0000-0061-000000000040', '00000000-0000-0000-0010-000000000007', '00000000-0000-0000-0040-000000000005', '00000000-0000-0000-0050-000000000010', 'VALID', now()),
  ('00000000-0000-0000-0070-000000000010', 'TKT-DEMO0010', '00000000-0000-0000-0060-000000000004', '00000000-0000-0000-0061-000000000040', '00000000-0000-0000-0010-000000000007', '00000000-0000-0000-0040-000000000005', '00000000-0000-0000-0050-000000000010', 'VALID', now());

-- Mark one demo ticket as already checked in
UPDATE tickets SET status = 'USED', checked_in_at = now(), checked_in_by = '00000000-0000-0000-0010-000000000003'
WHERE ticket_code = 'TKT-DEMO0004';

-- Keep inventory consistent with the reservations above
UPDATE ticket_categories tc
SET remaining_quantity = tc.total_quantity - COALESCE((
        SELECT SUM(bi.quantity) FROM booking_items bi
        JOIN bookings b ON b.id = bi.booking_id
        WHERE bi.ticket_category_id = tc.id AND b.status IN ('PENDING', 'CONFIRMED')), 0);

-- Denormalised "from" price used for price filtering/sorting
UPDATE events e
SET min_price = (SELECT MIN(price) FROM ticket_categories tc WHERE tc.event_id = e.id AND tc.active);

INSERT INTO notifications (id, user_id, type, title, message, reference_id, status, created_at, sent_at) VALUES
  ('00000000-0000-0000-0090-000000000001', '00000000-0000-0000-0010-000000000005', 'BOOKING_CONFIRMED', 'Booking confirmed', 'Your booking BK-DEMO0001 is confirmed.', '00000000-0000-0000-0060-000000000001', 'SENT', now(), now()),
  ('00000000-0000-0000-0090-000000000002', '00000000-0000-0000-0010-000000000005', 'TICKETS_ISSUED', 'Tickets issued', '3 tickets were issued for booking BK-DEMO0001.', '00000000-0000-0000-0060-000000000001', 'SENT', now(), now());
