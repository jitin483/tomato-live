#!/bin/sh
# Creates one schema per service, granted to the application user.
set -e
for db in auth order restaurant rider dispatch payment tracking support; do
  MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -e "CREATE DATABASE IF NOT EXISTS ${db}_db; GRANT ALL ON ${db}_db.* TO '$MYSQL_USER'@'%';"
done
