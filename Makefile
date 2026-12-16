# Navigation — developer shortcuts. Requires JDK 21 as JAVA_HOME for backend builds (see README).

.PHONY: help up down logs backend frontend build-backend build-frontend test lint clean

help:
	@echo "Navigation make targets:"
	@echo "  up              - docker compose up (postgres, backend, frontend, nginx, minio)"
	@echo "  up-observability- also start prometheus + grafana"
	@echo "  down            - stop and remove containers"
	@echo "  logs            - tail all container logs"
	@echo "  backend         - run backend locally (mvn spring-boot:run)"
	@echo "  frontend        - run frontend dev server (ng serve, proxied to :8085)"
	@echo "  build-backend   - mvn verify (build + test)"
	@echo "  build-frontend  - ng build"
	@echo "  test            - run backend + frontend tests"
	@echo "  lint            - ng lint"

up: build-backend
	docker compose up --build

up-observability: build-backend
	docker compose --profile observability up --build

down:
	docker compose down

logs:
	docker compose logs -f

backend:
	cd navigation-backend && mvn spring-boot:run

frontend:
	cd navigation-frontend && npm start

build-backend:
	cd navigation-backend && mvn -B verify

build-frontend:
	cd navigation-frontend && npm ci && npx ng build

test:
	cd navigation-backend && mvn -B test
	cd navigation-frontend && npx ng test --watch=false --browsers=ChromeHeadless

lint:
	cd navigation-frontend && npx ng lint

clean:
	cd navigation-backend && mvn clean
	rm -rf navigation-frontend/dist navigation-frontend/.angular
