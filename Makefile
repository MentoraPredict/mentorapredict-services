# Local development shortcuts. Run `make help` for the list.
#
# Module C is an overlay on the Module A environment: compose.yml stays untouched.

COMPOSE := docker compose -f compose.yml -f compose.modulo-c.yml
MODULO_C_SERVICES := classroom-service content-service assignment-service quiz-service grading-service attendance-service attendance-compliance-service analytics-service reporting-service risk-service
# Override to start a subset on a small machine: make up-c SERVICES=classroom-service
SERVICES ?= $(MODULO_C_SERVICES)

.PHONY: help up-c seed ps logs down

help:
	@echo "make up-c   Build and start the ten Module C services and their dependencies."
	@echo "            Use SERVICES=\"classroom-service ...\" to start only some of them."
	@echo "make seed   Apply the Module C seeds (safe to run more than once)."
	@echo "make ps     Show the containers and their health."
	@echo "make logs   Follow the logs of the environment."
	@echo "make down   Stop and remove the containers."

up-c:
	$(COMPOSE) --profile modulo-c up -d --build $(SERVICES)
	@echo "Module C is starting. Run 'make ps' to check health."

seed:
	$(COMPOSE) up -d --wait postgres
	$(COMPOSE) --profile modulo-c run --rm --no-deps db-init
	$(COMPOSE) --profile modulo-c run --rm --no-deps seed

ps:
	$(COMPOSE) --profile modulo-c ps

logs:
	$(COMPOSE) --profile modulo-c logs -f --tail=100

down:
	$(COMPOSE) --profile modulo-c down
