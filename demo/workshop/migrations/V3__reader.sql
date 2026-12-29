-- The role of the MCP server: it can read the schema and nothing else. The password is for the demo only.
do $$
begin
    if not exists (select from pg_roles where rolname = 'charon_reader') then
        create role charon_reader login password 'charon-demo';
    end if;
end $$;
grant usage on schema workshop to charon_reader;
grant select on all tables in schema workshop to charon_reader;
alter default privileges in schema workshop grant select on tables to charon_reader;
