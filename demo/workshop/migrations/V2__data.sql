-- Invented people; example.com belongs to nobody.
insert into workshop.customer (full_name, email, phone, birth_date, city, created_at) values
    ('Ada Lindt',    'ada.lindt@example.com',    '+49 30 5550101', '1984-03-12', 'Berlin',  '2026-01-10 09:00+00'),
    ('Boris Hahn',   'boris.hahn@example.com',   '+49 40 5550102', '1979-11-02', 'Hamburg', '2026-02-03 14:30+00'),
    ('Clara Vogt',   'clara.vogt@example.com',   null,             '1991-07-25', 'Berlin',  '2026-03-21 11:15+00'),
    ('Deniz Aksoy',  'deniz.aksoy@example.com',  '+49 89 5550104', null,         'Munich',  '2026-05-05 16:45+00');

insert into workshop.product (name, category, list_price) values
    ('Oak table', 'furniture', 890.00),
    ('Ash stool', 'furniture', 140.00),
    ('Copper lamp', 'lighting', 210.00),
    ('Wall mirror', 'decor', 175.50);

insert into workshop.stock (product_id, quantity, reorder_at) values (1, 2, 1), (2, 14, 5), (3, 0, 3), (4, 6, 2);

insert into workshop.customer_order (customer_id, status, ordered_at, due_date) values
    (1, 'delivered',   '2026-01-12 10:00+00', '2026-02-10'),
    (1, 'in_progress', '2026-06-01 08:20+00', '2026-07-15'),
    (2, 'delivered',   '2026-02-04 09:10+00', '2026-02-28'),
    (3, 'cancelled',   '2026-03-22 12:00+00', null),
    (4, 'new',         '2026-06-18 17:05+00', '2026-08-01');

insert into workshop.order_item (order_id, line, product_id, quantity, unit_price) values
    (1, 1, 1, 1, 890.00), (1, 2, 2, 4, 130.00),
    (2, 1, 3, 2, 210.00),
    (3, 1, 4, 1, 175.50), (3, 2, 3, 1, 199.00),
    (4, 1, 2, 2, 140.00),
    (5, 1, 1, 1, 890.00), (5, 2, 4, 2, 170.00);
