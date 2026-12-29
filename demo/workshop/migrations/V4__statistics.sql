-- Autovacuum would do this later; the catalog of the MCP server shows the statistics.
analyze workshop.customer, workshop.product, workshop.stock, workshop.customer_order, workshop.order_item;
