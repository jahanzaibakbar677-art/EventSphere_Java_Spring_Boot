-- Reference data required in every environment
INSERT INTO roles (id, name) VALUES
    ('00000000-0000-0000-0000-000000000001', 'ADMIN'),
    ('00000000-0000-0000-0000-000000000002', 'ORGANIZER'),
    ('00000000-0000-0000-0000-000000000003', 'CUSTOMER');

INSERT INTO event_categories (id, code, name, description) VALUES
    ('00000000-0000-0000-0001-000000000001', 'CONCERT',    'Concerts',    'Live music performances'),
    ('00000000-0000-0000-0001-000000000002', 'CONFERENCE', 'Conferences', 'Multi-session professional conferences'),
    ('00000000-0000-0000-0001-000000000003', 'TECHNOLOGY', 'Technology',  'Tech meetups, hackathons and product launches'),
    ('00000000-0000-0000-0001-000000000004', 'SPORTS',     'Sports',      'Matches, tournaments and races'),
    ('00000000-0000-0000-0001-000000000005', 'WORKSHOP',   'Workshops',   'Hands-on training sessions'),
    ('00000000-0000-0000-0001-000000000006', 'FESTIVAL',   'Festivals',   'Multi-day cultural and music festivals'),
    ('00000000-0000-0000-0001-000000000007', 'BUSINESS',   'Business',    'Networking, summits and expos'),
    ('00000000-0000-0000-0001-000000000008', 'EDUCATION',  'Education',   'Lectures, courses and academic events');
