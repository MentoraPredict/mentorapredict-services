"""What each Terraform layer of an environment receives. No command runs here.

deploy-environment.py applies the layers; the manual guide of QA (infra/guides) fills the same
variables by hand, from the example files, whose names a test keeps in step with these.
"""

from dataclasses import dataclass


ADMINISTRATOR = "adminmentorapredict"
# The account the load tests sign in with; load-tests.py names the same one.
LOAD_TEST_ACCOUNT = "pruebascarga"
REALM = "mentora"
# The database of identity-service in AWS: RDS reserves the word "identity".
IDENTITY_DATABASE = "idn"
TENANT_DATABASE = "ten"
AUDIT_DATABASE = "aud"
# The services that publish or read events, and the prefix of the variables that turn them on.
EVENT_SERVICES = {"identity-service": "IDN", "tenant-service": "TEN", "audit-service": "AUD"}
# The port of the tunnel to the administration console of Keycloak.
CONSOLE_PORT = 8180
# Production runs in the first region and is rebuilt in the second if the first one fails.
PRIMARY_REGION = "us-east-1"
RECOVERY_REGION = "us-west-2"
# The vault of the recovery region, and how the backup of each database of the primary ends.
RECOVERY_VAULT = "mp-prod-usw2-recovery"
DATABASES = {
    "identity": ":cluster:mp-prod-use1-idn-db",
    "keycloak": ":cluster:mp-prod-use1-kc-db",
    "tenant": ":cluster:mp-prod-use1-ten-db",
    "audit": ":cluster:mp-prod-use1-aud-db",
    "n8n": ":db:mp-prod-use1-n8n-db",
}
# The client of Keycloak whose address of return is the public one of the environment.
KEYCLOAK_CLIENT = "identity-service"
# Where the installed mobile application receives the answer of a sign-in.
MOBILE_RETURN_URL = "mentorapredict://callback"

# What each image is built from: an image whose sources did not change is still the right one.
SHARED_SOURCES = ("libs", "build-logic", "gradle", "config", "settings.gradle.kts",
                  "build.gradle.kts", "gradle.properties", "gradlew")
IMAGE_SOURCES = {
    "identity-service": ("services/identity-service",) + SHARED_SOURCES,
    "tenant-service": ("services/tenant-service",) + SHARED_SOURCES,
    "audit-service": ("services/audit-service",) + SHARED_SOURCES,
    "eureka-server": ("services/eureka-server",) + SHARED_SOURCES,
    "classroom-service": ("services/classroom-service",) + SHARED_SOURCES,
    "attendance-service": ("services/attendance-service",) + SHARED_SOURCES,
    "keycloak": ("infra/keycloak",),
}

# The Module C services of QA and the database roles that 81-modulo-c-databases creates.
MODULE_C = {
    "AUL": {"service": "classroom-service", "runtime_role": "svc_aul",
            "migration_role": "svc_aul_owner"},
    "ATT": {"service": "attendance-service", "runtime_role": "svc_att",
            "migration_role": "svc_att_owner"},
}

# The key of each layer in the state bucket, as in its backend.hcl.example.
STATE_KEYS = {
    "15-shared": "15-shared/terraform.tfstate",
    "40-network": "40-red/terraform.tfstate",
    "57-connectivity": "57-connectivity/terraform.tfstate",
    "60-platform": "60-platform/terraform.tfstate",
    "62-brokers": "62-brokers/terraform.tfstate",
    "63-audit-data": "63-audit-data/terraform.tfstate",
    "64-tenant-data": "64-tenant-data/terraform.tfstate",
    "65-n8n": "65-n8n/terraform.tfstate",
    "66-identity-data": "66-identity-data/terraform.tfstate",
    "67-keycloak-data": "67-keycloak-data/terraform.tfstate",
    "68-backups": "68-backups/terraform.tfstate",
    "70-edge": "70-edge/terraform.tfstate",
    "77-modulo-b-security": "77-modulo-b-security/terraform.tfstate",
    "79-modulo-b-databases": "79-modulo-b-databases/terraform.tfstate",
    "80-modulo-c": "80-modulo-c/terraform.tfstate",
    "81-modulo-c-databases": "81-modulo-c-databases/terraform.tfstate",
    "82-modulo-c-topics": "82-modulo-c-topics/terraform.tfstate",
    "83-modulo-c-ecs": "83-modulo-c-ecs/terraform.tfstate",
    "84-modulo-b-ecs": "84-modulo-b-ecs/terraform.tfstate",
}


@dataclass(frozen=True)
class Settings:
    """One environment in one account."""

    name: str  # qa or prod
    account: str
    region: str
    bucket: str
    web_bucket: str
    cost_center: str = "academico"
    version: str = "cd"

    @property
    def production(self) -> bool:
        return self.name == "prod"

    @property
    def replicates(self) -> bool:
        """Whether what is created here is also copied to the recovery region."""
        return self.production and self.region == PRIMARY_REGION

    @property
    def terraform_environment(self) -> str:
        return "produccion" if self.production else "staging"

    @property
    def secret_prefix(self) -> str:
        return f"mp-{self.name}"

    @property
    def key_alias(self) -> str:
        return f"alias/mp-{self.terraform_environment}-estado-iac"

    @property
    def confidentiality(self) -> str:
        return "datos-personales" if self.production else "interno"

    @property
    def zones(self) -> list[str]:
        return [self.region + letter for letter in "ab"]

    @property
    def issuer(self) -> str:
        return f"https://identity.{self.name}.mentorapredict.internal"

    @property
    def lab_role(self) -> str:
        return f"arn:aws:iam::{self.account}:role/LabRole"

    @property
    def web_origin(self) -> str:
        return f"http://{self.web_bucket}.s3-website-{self.region}.amazonaws.com"

    @property
    def logs_bucket(self) -> str:
        """Access logs of the internal load balancer."""
        return f"mentora-{self.name}-alb-logs-{self.account}-{self.region}"

    def image(self, service: str, digest: str) -> str:
        return f"{self.account}.dkr.ecr.{self.region}.amazonaws.com/{service}@{digest}"


def tags(settings: Settings) -> dict:
    return {"region": settings.region, "owner": "plataforma", "cost_center": settings.cost_center,
            "confidentiality": settings.confidentiality,
            "infrastructure_version": settings.version}


def platform_tags(settings: Settings) -> dict:
    return tags(settings) | {"environment": settings.terraform_environment}


def shared(settings: Settings, repositories: list[str]) -> dict:
    variables = tags(settings) | {"repositories": {name: {"consumer_account_ids": []}
                                                   for name in repositories}}
    if settings.replicates:
        variables["replication_destination"] = {"region": RECOVERY_REGION,
                                                "registry_id": settings.account}
    return variables


def network(settings: Settings) -> dict:
    # This layer names its variables in Spanish.
    return {"region": settings.region, "zonas": settings.zones,
            "entorno": settings.terraform_environment, "propietario": "plataforma",
            "centro_costo": settings.cost_center, "modulo": "a",
            "confidencialidad": settings.confidentiality, "version_infra": settings.version}


def connectivity(settings: Settings, net: dict, ami: str) -> dict:
    return platform_tags(settings) | {
        "module": "a",
        "vpc_id": net["vpc_id"],
        "management_subnets": dict(zip(settings.zones, net["subnet_ids_by_tier"]["gestion"])),
        "ami_id": ami,
        "instance_profile_name": "LabInstanceProfile",
    }


def identity_data(settings: Settings, net: dict, bastion: dict, backup: str = "") -> dict:
    return keycloak_data(settings, net, bastion, backup) | {
        "valkey_nodes": 2 if settings.production else 1,
        "valkey_node_type": "cache.t4g.small" if settings.production else "cache.t4g.micro",
    }


def keycloak_data(settings: Settings, net: dict, bastion: dict, backup: str = "") -> dict:
    variables = platform_tags(settings) | {
        "vpc_id": net["vpc_id"],
        "data_subnet_ids": net["subnet_ids_by_tier"]["datos"],
        "database_engine": "aurora" if settings.production else "rds",
        "bastion_security_group_id": bastion["security_group_id"],
    }
    if backup:
        variables["database_snapshot_identifier"] = backup
    return variables


def identity_service(settings: Settings, image: str, identity: dict, secrets: dict) -> dict:
    service = {
        "image": image,
        "port": 8080,
        # Two vCPU: every sign-in hashes the password with Argon2id, which is CPU, and with 0.5 vCPU the
        # task reached 100 % at about 25 requests per second, and one whole vCPU was not enough either.
        # Fargate asks 4 GB of memory at least for 2 vCPU.
        "cpu": 2048,
        "memory": 4096,
        "desired_count": 2 if settings.production else 1,
        "health_check_grace_seconds": 180,
        "environment": {
            "SPRING_PROFILES_ACTIVE": settings.name,
            # libs/discovery turns the Eureka client on and points it at localhost, so a service
            # that finds no registry fails to start. This layer has none to give it.
            "EUREKA_ENABLED": "false",
            "DB_URL": f"jdbc:postgresql://{identity['database_address']}:5432/{IDENTITY_DATABASE}?sslmode=require",
            "DB_USER": "idn_app",
            "DB_MIGRATION_USER": "idn_migrator",
            "IDN_ISSUER": settings.issuer,
            "IDN_AUTHORIZATION_STATE_PUBLISH_ENABLED": "true",
            "IDN_FIRST_ADMINISTRATOR_USERNAME": ADMINISTRATOR,
            # The administrator signs in with a password alone until MPC-84 adds a second factor.
            "IDN_ADMIN_PASSWORD_SIGN_IN": "true",
            # API Gateway and the ALB each add one address to X-Forwarded-For.
            "IDN_FORWARDED_HOPS": "2",
            "IDN_SESSION_COOKIE_PATH": f"/{settings.name}/v1/sessions",
            "IDN_WEB_ORIGINS": "",
            "IDN_SIGN_IN_CALLBACK_URL": "",
            "IDN_SIGN_IN_RETURN_URLS": "",
        },
        "secrets": {name: secrets[name] for name in (
            "DB_PASSWORD", "DB_MIGRATION_PASSWORD", "IDN_SIGNING_KEY", "IDN_EMERGENCY_KEY",
            "IDN_PROVIDER_SECRETS_KEY", "IDN_FIRST_ADMINISTRATOR_PASSWORD",
            "IDN_KEYCLOAK_CLIENT_SECRET")}
        | {"IDN_VALKEY_URL": f"{identity['valkey_secret_arn']}:url::"},
    }
    # Also in production while it is a laboratory with fictitious data and keeps load tests: an
    # administrator whose password is not temporary has to go before real data.
    if "IDN_LOAD_TEST_PASSWORD" in secrets:
        service["environment"]["IDN_LOAD_TEST_USERNAME"] = LOAD_TEST_ACCOUNT
        service["secrets"]["IDN_LOAD_TEST_PASSWORD"] = secrets["IDN_LOAD_TEST_PASSWORD"]
    return service


def tenant_data(settings: Settings, net: dict, bastion: dict, backup: str = "") -> dict:
    return keycloak_data(settings, net, bastion, backup)


def tenant_service(settings: Settings, image: str, tenant: dict, identity: dict, secrets: dict,
                   alb_dns: str) -> dict:
    """It reaches identity-service through the internal ALB, for its keys and the denials.

    Only the tokens of identity-service are accepted: Keycloak is not set.
    """
    return {
        "image": image,
        "port": 8080,
        "cpu": 512,
        "memory": 1024,
        "desired_count": 2 if settings.production else 1,
        "health_check_grace_seconds": 180,
        "environment": {
            "SPRING_PROFILES_ACTIVE": settings.name,
            "DB_URL": f"jdbc:postgresql://{tenant['database_address']}:5432/{TENANT_DATABASE}?sslmode=require",
            "DB_USER": "ten_app",
            "DB_MIGRATION_USER": "ten_migrator",
            "TEN_IDENTITY_ISSUER": settings.issuer,
            "TEN_IDENTITY_JWKS_URI": f"http://{alb_dns}/oauth2/jwks",
            "MENTORA_PERMISSIONS_IDENTITY_URL": f"http://{alb_dns}",
        },
        "secrets": {
            "DB_PASSWORD": secrets["TEN_DB_PASSWORD"],
            "DB_MIGRATION_PASSWORD": secrets["TEN_DB_MIGRATION_PASSWORD"],
            # The same Valkey identity-service writes the authorization state to.
            "TEN_VALKEY_URL": f"{identity['valkey_secret_arn']}:url::",
        },
    }


def audit_data(settings: Settings, net: dict, bastion: dict, backup: str = "") -> dict:
    return keycloak_data(settings, net, bastion, backup)


def audit_service(settings: Settings, image: str, audit: dict, identity: dict, secrets: dict,
                  alb_dns: str) -> dict:
    """It only reads: the events of the other services and the keys of identity-service."""
    return {
        "image": image,
        "port": 8080,
        "cpu": 512,
        "memory": 1024,
        # Several instances may run the jobs at once.
        "desired_count": 2 if settings.production else 1,
        "health_check_grace_seconds": 180,
        "environment": {
            "SPRING_PROFILES_ACTIVE": settings.name,
            "DB_URL": f"jdbc:postgresql://{audit['database_address']}:5432/{AUDIT_DATABASE}?sslmode=require",
            "DB_USER": "aud_app",
            "DB_MIGRATION_USER": "aud_migrator",
            "AUD_IDENTITY_ISSUER": settings.issuer,
            "AUD_IDENTITY_JWKS_URI": f"http://{alb_dns}/oauth2/jwks",
            "MENTORA_PERMISSIONS_IDENTITY_URL": f"http://{alb_dns}",
            "AUD_JOBS_ENABLED": "true",
            "AUD_SIGNING_KEY_ID": "audit-1",
        },
        "secrets": {
            "DB_PASSWORD": secrets["AUD_DB_PASSWORD"],
            "DB_MIGRATION_PASSWORD": secrets["AUD_DB_MIGRATION_PASSWORD"],
            "AUD_SIGNING_KEY": secrets["AUD_SIGNING_KEY"],
            "AUD_SIGNING_PUBLIC_KEY": secrets["AUD_SIGNING_PUBLIC_KEY"],
            # The authorization state each request is checked against.
            "AUD_VALKEY_URL": f"{identity['valkey_secret_arn']}:url::",
        },
    }


def connect_events(services: dict, kafka: str) -> None:
    """Turns the events on, once there is a broker to reach."""
    for name, prefix in EVENT_SERVICES.items():
        if name in services:
            services[name]["environment"].update({
                f"{prefix}_EVENTS_ENABLED": "true",
                f"{prefix}_KAFKA_BOOTSTRAP_SERVERS": kafka,
            })


def connect_discovery(services: dict, eureka: str | None) -> None:
    """Registers the services in Eureka, or turns registration off while there is none.

    Only the services of EVENT_SERVICES reach the load balancer of the registry.
    """
    variables = ({"EUREKA_ENABLED": "true", "EUREKA_URL": eureka} if eureka
                 else {"EUREKA_ENABLED": "false"})
    for name in EVENT_SERVICES:
        if name in services:
            services[name]["environment"].update(variables)


def connect_notices(identity: dict, rabbitmq: str, secrets: dict) -> None:
    """identity-service queues the notice of each invitation in RabbitMQ, as host:port."""
    host, port = rabbitmq.rsplit(":", 1)
    identity["environment"].update({
        "IDN_NOTICES_ENABLED": "true",
        "IDN_RABBITMQ_HOST": host,
        "IDN_RABBITMQ_PORT": port,
    })
    identity["secrets"].update({
        "IDN_RABBITMQ_USERNAME": secrets["rabbitmq_user"],
        "IDN_RABBITMQ_PASSWORD": secrets["rabbitmq_password"],
    })


def keycloak_service(settings: Settings, image: str, keycloak: dict, secrets: dict,
                     public: dict) -> dict:
    return {
        "image": image,
        "port": 8080,
        "cpu": 1024,
        "memory": 2048,
        "desired_count": 2 if settings.production else 1,
        "cluster_ports": [7800, 57800] if settings.production else [],
        # The first start prepares the database and imports the realm.
        "health_check_grace_seconds": 300,
        "environment": {
            "KC_DB_URL": f"jdbc:postgresql://{keycloak['database_address']}:5432/keycloak?sslmode=require",
            "KC_DB_USERNAME": "keycloak",
            "KC_HTTP_ENABLED": "true",
            "KC_PROXY_HEADERS": "forwarded",
            "KC_HOSTNAME": public["keycloak_url"],
            "KC_HOSTNAME_ADMIN": f"http://localhost:{CONSOLE_PORT}/auth",
            "KC_HOSTNAME_BACKCHANNEL_DYNAMIC": "true",
            "KC_BOOTSTRAP_ADMIN_USERNAME": "admin",
            "MENTORA_IDENTITY_REDIRECT_URI": f"{public['public_url']}/v1/redirect-sign-ins/callback",
            "MENTORA_ADMINISTRATOR_USERNAME": ADMINISTRATOR,
        },
        "secrets": {name: secrets[name] for name in (
            "KC_DB_PASSWORD", "KC_BOOTSTRAP_ADMIN_PASSWORD", "MENTORA_IDENTITY_CLIENT_SECRET",
            "MENTORA_ADMINISTRATOR_PASSWORD")},
    }


def platform(settings: Settings, net: dict, bastion: dict, identity: dict, keycloak: dict,
             tenant: dict, audit: dict, images: dict, secrets: dict, public: dict | None = None,
             alb_dns: str | None = None, kafka: str | None = None,
             rabbitmq: str | None = None, eureka: str | None = None) -> dict:
    """60-platform. Without the public addresses only identity-service and the ALB are created.

    Keycloak needs the address API Gateway gives, and API Gateway needs the ALB: the first start
    goes through this function twice. tenant-service and audit-service wait for the second too:
    they need the address of the ALB to reach identity-service. The events and the invitation
    notices are turned on when the addresses of Kafka and RabbitMQ are known, after 62-brokers.
    """
    services = {"identity-service": identity_service(
        settings, images["identity-service"], identity, secrets)}
    routes = {"identity-service": {"path_patterns": ["/v1/*", "/oauth2/*"], "priority": 10}}
    connections = {
        "identity-database": {"service": "identity-service", "port": 5432,
                              "security_group_id": identity["database_security_group_id"]},
        "identity-valkey": {"service": "identity-service", "port": 6379,
                            "security_group_id": identity["valkey_security_group_id"]},
    }
    if public:
        services["identity-service"]["environment"].update({
            "IDN_WEB_ORIGINS": public["origin"],
            "IDN_SIGN_IN_CALLBACK_URL": f"{public['public_url']}/v1/redirect-sign-ins/callback",
            "IDN_SIGN_IN_RETURN_URLS": f"{public['public_url']}/web/callback,{MOBILE_RETURN_URL}",
            "IDN_KEYCLOAK_BASE_URL": f"http://{alb_dns}/auth",
            "IDN_KEYCLOAK_ALLOWED_BASE_URLS": f"http://{alb_dns}/auth",
            "IDN_KEYCLOAK_PUBLIC_URL": public["keycloak_url"],
            "IDN_FIRST_ADMINISTRATOR_KEYCLOAK_USERNAME": ADMINISTRATOR,
        })
        services["keycloak"] = keycloak_service(
            settings, images["keycloak"], keycloak, secrets, public)
        routes["keycloak"] = {"path_patterns": ["/auth/*"], "priority": 20,
                              "health_check_path": f"/auth/realms/{REALM}"}
        connections["keycloak-database"] = {
            "service": "keycloak", "port": 5432,
            "security_group_id": keycloak["database_security_group_id"]}
        services["tenant-service"] = tenant_service(
            settings, images["tenant-service"], tenant, identity, secrets, alb_dns)
        # Before the /v1/* of identity-service. A rule of the ALB takes five patterns at most.
        routes["tenant-service"] = {
            "path_patterns": ["/v1/institution", "/v1/institution/history", "/v1/modules*",
                              "/v1/module-settings", "/v1/parameters*"],
            "priority": 5}
        connections["tenant-database"] = {
            "service": "tenant-service", "port": 5432,
            "security_group_id": tenant["database_security_group_id"]}
        connections["tenant-valkey"] = {
            "service": "tenant-service", "port": 6379,
            "security_group_id": identity["valkey_security_group_id"]}
        services["audit-service"] = audit_service(
            settings, images["audit-service"], audit, identity, secrets, alb_dns)
        routes["audit-service"] = {
            "path_patterns": ["/v1/audit-records*", "/v1/integrity-*", "/v1/anomaly-alerts",
                              "/v1/access-reports", "/v1/breaches*"],
            "priority": 4}
        connections["audit-database"] = {
            "service": "audit-service", "port": 5432,
            "security_group_id": audit["database_security_group_id"]}
        connections["audit-valkey"] = {
            "service": "audit-service", "port": 6379,
            "security_group_id": identity["valkey_security_group_id"]}
    if kafka:
        connect_events(services, kafka)
    if rabbitmq:
        connect_notices(services["identity-service"], rabbitmq, secrets)
    connect_discovery(services, eureka)
    return platform_tags(settings) | {
        "vpc_id": net["vpc_id"],
        "subnet_ids": net["subnet_ids_by_tier"]["aplicacion"],
        "execution_role_arn": settings.lab_role,
        "services": services,
        "alb": {"listener_port": 80, "routes": routes, "access_logs_bucket": settings.logs_bucket},
        "alb_callers": ["identity-service"]
        + (["tenant-service", "audit-service"] if public else []),
        "bastion_security_group_id": bastion["security_group_id"],
        "data_connections": connections,
    }


def edge(settings: Settings, net: dict, alb: dict) -> dict:
    return platform_tags(settings) | {
        "vpc_id": net["vpc_id"],
        "subnet_ids": net["subnet_ids_by_tier"]["aplicacion"],
        "alb_arn": alb["arn"],
        "alb_security_group_id": alb["security_group_id"],
        "backend_uri": f"http://{alb['dns_name']}",
        "backend_port": 80,
        # Without a domain the API is published with the address of API Gateway.
        "enable_default_endpoint": True,
        "stage_name": settings.name,
        "web_path": "web",
        "web_origin": settings.web_origin,
        "keycloak_realm": REALM,
        # 500 per second leaves room for the load test (104 now, up to 4x with RATE_FACTOR). It is the
        # limit of each method of the API: raise it together with the profile of tests/load.
        "throttle": {"rate_limit": 500, "burst_limit": 1000},
    }


def brokers(settings: Settings, net: dict, cluster: dict, eureka_image: str,
            secrets: dict, bastion_security_group_id: str | None = None) -> dict:
    # Production replicates three nodes over its two zones; QA keeps one node of each.
    nodes = 3 if settings.production else 1
    rabbitmq = {"nodes": nodes, "user_secret_arn": secrets["rabbitmq_user"],
                "password_secret_arn": secrets["rabbitmq_password"]}
    if settings.production:
        rabbitmq["cookie_secret_arn"] = secrets["rabbitmq_cookie"]
    clients = {
        name: cluster["task_security_group_ids"][name]
        for name in EVENT_SERVICES if name in cluster["task_security_group_ids"]}
    # The bastion tunnels the Module C topic layer to the private NLB.
    if bastion_security_group_id:
        clients["bastion"] = bastion_security_group_id
    return platform_tags(settings) | {
        "vpc_id": net["vpc_id"],
        "application_subnet_ids": net["subnet_ids_by_tier"]["aplicacion"],
        "cluster_name": cluster["cluster_name"],
        "execution_role_arn": settings.lab_role,
        "instance_profile_name": "LabInstanceProfile",
        "client_security_group_ids": clients,
        "kafka": {"nodes": nodes},
        "rabbitmq": rabbitmq,
        "eureka": {"image": eureka_image},
    }


def n8n(settings: Settings, net: dict, bastion: dict, cluster: dict, image: str, secrets: dict,
        certificate: str, brokers_security_group: str, backup: str = "") -> dict:
    return ({"db_snapshot_identifier": backup} if backup else {}) | platform_tags(settings) | {
        "vpc_id": net["vpc_id"],
        "cluster_name": cluster["cluster_name"],
        "application_subnet_ids": net["subnet_ids_by_tier"]["aplicacion"],
        "data_subnet_ids": net["subnet_ids_by_tier"]["datos"],
        "execution_role_arn": settings.lab_role,
        "image": image,
        "secret_arns": {"encryption_key": secrets["n8n_encryption_key"],
                        "db_password": secrets["n8n_db_password"]},
        "db_ca_certificate_file": certificate,
        "bastion_security_group_id": bastion["security_group_id"],
        "broker_security_group_id": brokers_security_group,
    }


def backups(settings: Settings, database_arns: list[str]) -> dict:
    variables = platform_tags(settings) | {"database_arns": database_arns,
                                           "role_arn": settings.lab_role}
    # After a recovery the backups stay in the region that took over.
    if settings.replicates:
        variables["copy_region"] = RECOVERY_REGION
    return variables


def module_c_data(settings: Settings, net: dict, kafka: dict,
                  bastion_security_group_id: str) -> dict:
    """80-modulo-c: shared databases, Valkey, secrets, task roles and SSM parameters.

    The task security groups belong to 83-modulo-c-ecs, so they are not known here: that layer
    opens the ingress of the database and cache security groups. The bastion is opened now,
    because 81-modulo-c-databases and 82-modulo-c-topics reach the private endpoints through it.
    """
    variables = tags(settings) | {
        "account_id": settings.account,
        "environment": settings.terraform_environment,
        "vpc_id": net["vpc_id"],
        "data_subnet_ids": net["subnet_ids_by_tier"]["datos"],
        "kafka_bootstrap_brokers": kafka["kafka_bootstrap_servers"],
        "kafka_cluster_arn": "",
        "additional_kafka_read_topics": {},
        "postgres_client_security_group_ids": [bastion_security_group_id],
        "valkey_client_security_group_ids": [],
        "bastion_security_group_id": bastion_security_group_id,
        "create_service_roles": settings.production,
        "role_name_prefix": f"mentora-{settings.name}",
        "ssm_prefix": f"/mentora/{settings.terraform_environment}/modulo-c",
    }
    # The Learner Lab cannot create IAM roles, so every service reuses LabRole.
    if not settings.production:
        variables["existing_service_role_arn"] = settings.lab_role
    return variables


def module_c_databases(settings: Settings, host: str, port: int) -> dict:
    """81-modulo-c-databases, reached through the bastion tunnel."""
    return {"region": settings.region, "state_bucket": settings.bucket,
            "state_key": STATE_KEYS["80-modulo-c"], "state_region": settings.region,
            "master_dbname": "postgres", "database_host": host, "database_port": port}


def module_c_topics(settings: Settings, bootstrap: str) -> dict:
    """82-modulo-c-topics. The bootstrap address is the one the tunnel answers."""
    return {"region": settings.region, "kafka_bootstrap_brokers": bootstrap,
            "kafka_replication_factor": 1, "kafka_tls_enabled": False,
            "kafka_iam_auth_enabled": False, "kafka_iam_role_arn": None}


def module_c_ecs(settings: Settings, net: dict, cluster: dict, kafka: dict,
                 images: dict, identity: dict) -> dict:
    """83-modulo-c-ecs: the AUL and ATT Fargate services on the shared cluster."""
    profiles = {
        "AUL": {
            "port": 8080, "cpu": 512, "memory": 1024, "desired_count": 1,
            "min_count": 1, "max_count": 2, "target_cpu": 60, "target_memory": 70,
            "db_pool_max": 5, "health_check_grace_period_seconds": 180,
            "environment": {
                "DB_RUNTIME_ROLE": MODULE_C["AUL"]["runtime_role"],
                "DB_MIGRATION_ROLE": MODULE_C["AUL"]["migration_role"],
                "CACHE_ENABLED": "true",
                "AUL_EVENTS_ENABLED": "true",
                "AUL_ACTIVITY_BATCH_ENABLED": "true",
                "ATT_GRPC_PORT": "9095",
                "JWT_AUDIENCE": "mentora-api",
            },
        },
        "ATT": {
            "port": 8080, "cpu": 512, "memory": 1024, "desired_count": 1,
            "min_count": 1, "max_count": 2, "target_cpu": 60, "target_memory": 70,
            "db_pool_max": 5, "health_check_grace_period_seconds": 240,
            "extra_ports": [{"name": "grpc", "port": 9095, "app_protocol": "grpc"}],
            "environment": {
                "DB_RUNTIME_ROLE": MODULE_C["ATT"]["runtime_role"],
                "DB_MIGRATION_ROLE": MODULE_C["ATT"]["migration_role"],
                "ATT_EVENTS_ENABLED": "true",
                "JWT_AUDIENCE": "mentora-api,attendance-service,classroom-service",
            },
        },
    }
    return platform_tags(settings) | {
        "cluster_name": cluster["cluster_name"],
        "execution_role_arn": settings.lab_role,
        "vpc_id": net["vpc_id"],
        "vpc_cidr_block": net["vpc_cidr_block"],
        "private_subnet_ids": net["subnet_ids_by_tier"]["aplicacion"],
        "data_state_bucket": settings.bucket,
        "data_state_key": STATE_KEYS["80-modulo-c"],
        "data_state_region": settings.region,
        "enabled_services": list(MODULE_C),
        "image_uris": {code: images[service["service"]]
                       for code, service in MODULE_C.items()},
        "service_profiles": profiles,
        # identity-service signs the access tokens; its keys are served through the internal ALB.
        # Both Module C services register in and resolve attendance-service through Eureka; the
        # broker NLB security group is opened from the Module C task security groups by layer 83.
        "common_environment": {
            "JWT_ISSUER_URI": settings.issuer,
            "JWT_JWK_SET_URI": f"http://{cluster['alb']['dns_name']}/oauth2/jwks",
            "EUREKA_ENABLED": "true",
            "EUREKA_URL": kafka["eureka_url"],
        },
        "additional_kafka_read_topics": {},
        "database_max_connections": 10,
        "kafka_bootstrap_brokers": kafka["kafka_bootstrap_servers"],
        "kafka_cluster_arn": "",
        "kafka_security_group_id": kafka["kafka_security_group_id"],
        "kafka_port": 9092,
        "s3_prefix_list_id": None,
        "vpc_endpoint_security_group_ids": [],
        "alb_listener_arn": cluster["alb"]["listener_arn"],
        "alb_security_group_id": cluster["alb"]["security_group_id"],
        "alb_port": 80,
        "eureka_security_group_id": kafka["nlb_security_group_id"],
        "eureka_port": 8761,
        "target_group_arns": {},
        "service_dependencies": {"classroom-service": ["attendance-service"]},
        "log_retention_days": 30,
        "log_kms_key_arn": None,
        "alarm_topic_arn": None,
        "ssm_prefix": f"/mentora/{settings.terraform_environment}/modulo-c",
        # classroom-service checks every token against the state identity-service publishes.
        "authorization_valkey_secret_arn": identity["valkey_secret_arn"],
        "authorization_valkey_security_group_id": identity["valkey_security_group_id"],
    }
