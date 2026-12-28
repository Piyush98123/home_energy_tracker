# Deploying to AWS with Docker, ECR, and EC2

This guide deploys all seven Spring Boot services as Docker containers on one EC2 instance. Container images are stored in Amazon ECR. PostgreSQL, Kafka, InfluxDB, the OIDC provider, SMTP, and Ollama are expected to be reachable at private or otherwise protected endpoints; the Compose file does not create those dependencies.

This is a single-instance deployment, not a highly available production architecture. EC2 and the Compose-managed application containers are a single failure domain. For production, consider an Application Load Balancer with HTTPS, private subnets, managed database/broker services, backups, monitoring, and a multi-instance container platform.

## What is included

- The root `Dockerfile` packages a previously built service JAR in a non-root Java 17 runtime container. Build the JAR with Maven before building its image.
- `.dockerignore` excludes Git metadata, editor files, and local environment files from image build contexts.
- `deploy/docker-compose.aws.yml` pulls seven service images from ECR, publishes only the API Gateway port, and supplies each service with its required runtime settings.
- Service addresses and infrastructure settings can be supplied through environment variables. Existing local defaults remain available for local development.
- `.env.aws.example` shows the variable names and formats. It contains placeholders, not working credentials. `.env.aws` is ignored by Git.

## 1. Prepare AWS infrastructure

Choose an AWS Region and create:

1. An ECR repository for each image (`api-gateway`, `user-service`, `device-service`, `ingestion-service`, `usage-service`, `alert-service`, and `insight-service`).
2. An EC2 instance running Amazon Linux 2023 (or another supported Linux distribution) with Docker and the Docker Compose plugin.
3. A private-network path from EC2 to PostgreSQL, Kafka, InfluxDB, the OIDC provider, SMTP, and Ollama. They may be managed services or separately deployed systems.

Create the ECR repositories once. For example, after setting `AWS_REGION`:

```sh
for service in api-gateway user-service device-service ingestion-service usage-service alert-service insight-service; do
  aws ecr create-repository --repository-name "$service" --region "$AWS_REGION"
done
```

If a repository already exists, skip it rather than treating the `RepositoryAlreadyExistsException` as success for other errors.

Provision a PostgreSQL database named `home_energy_tracker`. On first startup, User Service runs the Flyway migrations and creates the application schema; start it before Device and Alert Services. Configure the database security group to accept connections only from the EC2 instance or its security group.

Kafka must be reachable from EC2 and allow the application to connect to its configured bootstrap address. The current services configure the bootstrap servers but do not configure MSK IAM/SASL authentication. If using an authenticated Kafka cluster, add the appropriate Spring Kafka security configuration and client dependency before deployment. Do not expose an unauthenticated broker publicly.

Kafka's advertised broker addresses must also resolve and be reachable from the application containers, not just from the EC2 host.

InfluxDB must have the configured organization, bucket, and a token with only the permissions the application requires. Configure a real SMTP relay for production email; Mailpit in the local Compose file is for development. Insight Service expects an Ollama endpoint with the configured `deepseek-coder` model already available; if insights are not needed, omit or disable that service rather than leaving a dead endpoint.

## 2. Configure EC2 networking and IAM

- Attach an instance profile with ECR pull access (for example, the AWS-managed `AmazonEC2ContainerRegistryReadOnly` policy).
- Allow inbound traffic only to the API Gateway. Port `9000` is used in the Compose example; limit its source to trusted clients or to the load balancer's security group.
- Do not allow public inbound access to PostgreSQL, Kafka, InfluxDB, SMTP, or the internal Spring service ports.
- Restrict SSH to a trusted source, or use AWS Systems Manager Session Manager.
- Ensure EC2 can resolve and reach private service endpoints. Configure service security groups/network ACLs accordingly.

The example Compose file binds Gateway to `127.0.0.1` by default, suitable for a reverse proxy on the same instance. For an Application Load Balancer or direct testing from a trusted client, set `GATEWAY_BIND_ADDRESS=0.0.0.0` and allow port 9000 only from the load balancer's security group or that client's IP range. Direct port 9000 traffic is HTTP; use an HTTPS load balancer or reverse proxy for public traffic.

The current Gateway configuration permits unauthenticated actuator paths and exposes health details. Before making the endpoint internet-facing, block `/actuator/**` at the public edge or harden the Gateway security/actuator configuration; keep any load balancer health check restricted to the load balancer.

## 3. Build and push the seven images

Run these commands from the repository root on a machine with Java 17, the repository Maven wrapper, Docker, AWS CLI credentials that can push to the repositories, and a Docker target platform compatible with EC2. First package each service JAR with Maven; the Dockerfile then copies that built JAR into a small Java 17 runtime image.

```sh
export AWS_REGION=us-east-1
export AWS_ACCOUNT_ID=123456789012
export ECR_REGISTRY="${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com"
export IMAGE_TAG="$(git rev-parse --short HEAD)"

aws ecr get-login-password --region "$AWS_REGION" |
  docker login --username AWS --password-stdin "$ECR_REGISTRY"

for service in api-gateway user-service device-service ingestion-service usage-service alert-service insight-service; do
  bash user-service/mvnw -B -DskipTests -f "${service}/pom.xml" package
  case "$service" in
    api-gateway) port=9000 ;;
    user-service) port=8080 ;;
    device-service) port=8081 ;;
    ingestion-service) port=8082 ;;
    usage-service) port=8083 ;;
    alert-service) port=8084 ;;
    insight-service) port=8085 ;;
  esac
  docker build --build-arg SERVICE="$service" --build-arg PORT="$port" \
    -t "${ECR_REGISTRY}/${service}:${IMAGE_TAG}" .
  docker push "${ECR_REGISTRY}/${service}:${IMAGE_TAG}"
done
```

Use an immutable commit or release tag for `IMAGE_TAG`; avoid using `latest` as the only deployment identifier. Build for the same CPU architecture as the EC2 instance (for example, `linux/amd64` for x86_64 EC2 or `linux/arm64` for Graviton). Docker Buildx can be used when the build machine and EC2 architectures differ.

For a one-image smoke test, replace the loop with:

```sh
bash user-service/mvnw -B -DskipTests -f user-service/pom.xml package
docker build --build-arg SERVICE=user-service -t "${ECR_REGISTRY}/user-service:${IMAGE_TAG}" .
docker push "${ECR_REGISTRY}/user-service:${IMAGE_TAG}"
```

## 4. Configure runtime values on EC2

From your workstation, create the deployment directory and copy the Compose file and example environment file to EC2:

```sh
ssh ec2-user@<EC2_HOST> 'mkdir -p ~/home-energy-tracker/deploy'
scp deploy/docker-compose.aws.yml ec2-user@<EC2_HOST>:~/home-energy-tracker/deploy/
scp .env.aws.example ec2-user@<EC2_HOST>:~/home-energy-tracker/
```

On EC2, create a private environment file from the copied example:

```sh
cd ~/home-energy-tracker
cp .env.aws.example .env.aws
chmod 600 .env.aws
```

Edit `.env.aws` with the actual account/Region, image tag, private endpoints, and credentials. Replace every `replace-me`, `your-*`, and sample account value. Keep `.env.aws` off Git and out of Docker build contexts. Prefer retrieving secrets from AWS Secrets Manager or Systems Manager Parameter Store during deployment rather than storing long-lived credentials in a file.

The important values are:

| Variable | Example / purpose |
| --- | --- |
| `ECR_REGISTRY` | `123456789012.dkr.ecr.us-east-1.amazonaws.com` |
| `IMAGE_TAG` | The same commit/release tag used when pushing images |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://private-db-host:5432/home_energy_tracker` |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | Private broker bootstrap host and port(s) |
| `INFLUX_URL`, `INFLUX_ORG`, `INFLUX_BUCKET` | InfluxDB endpoint and target organization/bucket |
| `INFLUX_TOKEN` | Secret token; do not commit it |
| `OIDC_ISSUER_URI`, `JWK_SET_URI` | Publicly reachable OIDC issuer/JWK endpoints matching the JWT `iss` claim |
| `SPRING_MAIL_*` | SMTP host, port, credentials, and TLS/auth settings |
| `OLLAMA_BASE_URL` | Ollama endpoint with the required model preloaded |

Gateway service URLs in Compose use the private Compose DNS names (`user-service`, `device-service`, and so on). The Usage Service similarly calls `user-service` and `device-service` internally. Do not replace these with `localhost`: inside a container, `localhost` refers to that same container. Usage API requests are routed through the Gateway, so internal service ports do not need public exposure.

The OIDC issuer must match the issuer embedded in access tokens and be reachable by the Gateway. Do not advertise an internal-only issuer URL if clients receive tokens with a different public issuer.

## 5. Pull images and start services

On EC2, install and start Docker and the Compose plugin using the instructions for the chosen Linux distribution. Add the deployment user to the Docker group or run Docker commands with `sudo`. The EC2 instance role should provide ECR pull authorization; do not copy developer AWS credentials onto the instance.

From the deployment directory, load the values and authenticate Docker to ECR:

```sh
cd ~/home-energy-tracker
export AWS_REGION=us-east-1
export ECR_REGISTRY=123456789012.dkr.ecr.us-east-1.amazonaws.com
aws ecr get-login-password --region "$AWS_REGION" |
  docker login --username AWS --password-stdin "$ECR_REGISTRY"

docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml pull user-service
docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml up -d user-service
docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml logs -f user-service
```

After logs show User Service started successfully and Flyway migrations completed, stop following logs with `Ctrl+C`, then start all services:

```sh
docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml pull
docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml up -d
docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml ps
docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml logs --tail=100
```

Check Gateway health locally on EC2:

```sh
curl --fail http://127.0.0.1:9000/actuator/health
```

Then test the public endpoint through the configured load balancer/reverse proxy or the restricted EC2 address. Authentication-protected API routes require a valid token from the configured OIDC provider.

## 6. Updating a deployment

Build and push each changed image with a new `IMAGE_TAG`, update that tag in `.env.aws`, then run:

```sh
docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml pull
docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml up -d
docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml ps
```

Keep the previous known-good image tag so you can restore it in `.env.aws` and re-run `docker compose up -d` if the rollout fails. Back up the database and InfluxDB independently; container replacement does not back up data in external services.

## Local validation

Build one image from the repository root:

```sh
bash user-service/mvnw -B -DskipTests -f user-service/pom.xml package
docker build --build-arg SERVICE=user-service -t user-service:local .
```

The AWS Compose file can be parsed without starting containers by providing a complete environment file:

```sh
docker compose --env-file .env.aws -f deploy/docker-compose.aws.yml config
```

This AWS Compose file is separate from `docker-compose.yml`, which remains the local development infrastructure configuration.
