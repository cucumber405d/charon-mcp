-- The demo database of the Appa platform: a small workshop that makes furniture and lamps to order.
create schema workshop;

create table workshop.customer (
    id         bigint generated always as identity primary key,
    full_name  text not null,
    email      text not null unique,
    phone      varchar(30),
    birth_date date,
    city       text not null,
    created_at timestamptz not null
);
comment on table workshop.customer is 'People who have ordered at least once';

create table workshop.product (
    id         bigint generated always as identity primary key,
    name       text not null unique,
    category   text not null check (category in ('furniture', 'lighting', 'decor')),
    list_price numeric(10, 2) not null check (list_price >= 0)
);

create table workshop.stock (
    product_id bigint primary key references workshop.product,
    quantity   integer not null check (quantity >= 0),
    reorder_at integer not null
);

create table workshop.customer_order (
    id          bigint generated always as identity primary key,
    customer_id bigint not null references workshop.customer,
    status      text not null check (status in ('new', 'in_progress', 'delivered', 'cancelled')),
    ordered_at  timestamptz not null,
    due_date    date
);
create index customer_order_customer on workshop.customer_order (customer_id);

create table workshop.order_item (
    order_id   bigint not null references workshop.customer_order,
    line       integer not null,
    product_id bigint not null references workshop.product,
    quantity   integer not null check (quantity > 0),
    unit_price numeric(10, 2) not null,
    primary key (order_id, line)
);
create index order_item_product on workshop.order_item (product_id);

create view workshop.order_total as
select o.id as order_id, o.customer_id, o.status, o.ordered_at, sum(i.quantity * i.unit_price) as total
from workshop.customer_order o join workshop.order_item i on i.order_id = o.id
group by o.id;
