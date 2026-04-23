#!/bin/bash

mvn -DskipTests=true clean package
mvn spring-boot:run -D spring.profiles.active=local
