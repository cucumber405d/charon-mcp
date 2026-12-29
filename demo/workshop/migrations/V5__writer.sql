-- The role for db.execute: it may work on orders and the warehouse and correct the city and the address of a
-- customer, but not change prices. The password is for the demo only.
do $$
begin
    if not exists (select from pg_roles where rolname = 'charon_writer') then
        create role charon_writer login password 'charon-demo';
    end if;
end $$;
grant usage on schema workshop to charon_writer;
grant select on workshop.customer, workshop.product, workshop.stock, workshop.customer_order, workshop.order_item
    to charon_writer;
grant insert, update, delete on workshop.stock, workshop.customer_order, workshop.order_item to charon_writer;
grant update (city, email) on workshop.customer to charon_writer;
