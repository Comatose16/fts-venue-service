# FTS infrastructure

Terraform for the venue-service AWS environments, plus the GitHub Actions
pipeline that deploys into them.

```
infra/
  bootstrap/           S3 bucket for Terraform state. Run once, local state.
  shared/              Account-wide resources. Today: the ECR repository.
  modules/venue_env/   One complete environment: VPC, RDS, ALB, ECS, IAM.
  envs/dev/            Dev, instantiating the module above.
```

Stage and prod are later a ~20-line `envs/stage/main.tf` with a different CIDR,
instance class, and `use_fargate_spot = false` — not a second copy of everything.

## What dev looks like when it's up

```
  internet
     |  :80
  [ ALB ]  public subnets, 2 AZs
     |  :8080 traffic          :8081 health  (/actuator/health/readiness)
  [ Fargate task ]  public subnet, public IP, SG allows the ALB only
     |  :5432
  [ RDS Postgres 17 ]  private subnets, SG allows the task SG only
```

**There is no NAT Gateway.** A NAT costs ~$32/month before any traffic moves
through it, which is more than everything else in dev combined. Instead the
Fargate task sits in a public subnet with a public IP so it can reach ECR and
Secrets Manager over the internet gateway. It is not actually reachable: its
security group accepts traffic only from the load balancer's security group.
Revisit this for prod, where private subnets plus VPC endpoints are worth the
money.

**The database password is never in this repo, and never in Terraform state.**
`manage_master_user_password = true` makes RDS generate it and store it in
Secrets Manager; the task definition references the secret ARN and ECS injects
it at container start.

Rough dev cost: ALB ~$16 + RDS db.t4g.micro ~$13 + Fargate Spot ~$4 ≈ **$33/month**.

## Where these commands run

Terraform needs AWS credentials and a shell. It does **not** need to be your
laptop. The reference environment for this repo is **AWS CloudShell** — a
browser terminal in the AWS console, already authenticated as your console
identity, nothing to install locally.

Two things about CloudShell worth knowing before you start:

- `$HOME` persists across sessions but is capped at **1 GB**. The AWS Terraform
  provider alone is ~600 MB, so keep the binary in `~/bin` and do the actual
  work under `/tmp`, which is wiped on restart. That is safe: state lives in S3,
  not on disk. After a restart, re-clone and `terraform init` picks up exactly
  where you left off.
- CloudShell's own region is irrelevant. The provider block pins `us-west-1`,
  so resources land there no matter which region you opened the shell in.

### CloudShell setup (once)

```bash
aws sts get-caller-identity        # confirm who you are before creating anything

mkdir -p ~/bin && cd ~/bin
TF_VER=$(curl -fsSL https://api.releases.hashicorp.com/v1/releases/terraform/latest | jq -r .version)
curl -fsSL -o tf.zip "https://releases.hashicorp.com/terraform/${TF_VER}/terraform_${TF_VER}_linux_amd64.zip"
unzip -oq tf.zip && rm tf.zip
echo 'export PATH="$HOME/bin:$PATH"' >> ~/.bashrc
export PATH="$HOME/bin:$PATH"
terraform -version                 # must be >= 1.10 for S3 native locking
```

### Each CloudShell session

`/tmp` is empty after a restart, so this is the resume point:

```bash
export PATH="$HOME/bin:$PATH"
export TF_PLUGIN_CACHE_DIR=/tmp/tfcache && mkdir -p "$TF_PLUGIN_CACHE_DIR"

cd /tmp && rm -rf vendor-service
git clone https://github.com/Comatose16/vendor-service.git
cd vendor-service && git checkout develop
```

A private repo will prompt for credentials: username is your GitHub handle,
password is a **personal access token** (github.com → Settings → Developer
settings → Personal access tokens), not your account password.

## First run

Everything below is one-time. You need Terraform ≥ 1.10 and AWS credentials
with admin-ish rights in your own account.

### 1. State bucket

```bash
cd infra/bootstrap
terraform init
terraform apply -var="state_bucket_name=comatose16-fts-tfstate"
```

Pick a globally unique name. Then put that name into the two `backend "s3"`
blocks that currently say `REPLACE_ME-fts-tfstate`:

- `infra/shared/main.tf`
- `infra/envs/dev/backend.tf`

There is no DynamoDB lock table — Terraform 1.10+ locks on S3 directly through
`use_lockfile = true`.

### 2. Shared ECR repository

```bash
cd ../shared
terraform init
terraform apply
```

### 3. Dev environment

```bash
cd ../envs/dev
terraform init
terraform apply
```

Ten to fifteen minutes, almost all of it RDS.

**The service will come up unhealthy, and that's expected.** The task definition
ships a placeholder nginx image because no application image exists yet. It
runs, it fails the `/actuator/health/readiness` check, and ECS recycles the task
every few minutes. The first CI deploy replaces the image and it goes green.
Don't debug this state — just push to `develop`.

Confirm `github_actions_role_name` in `envs/dev/variables.tf` matches the OIDC
role you already created. The module attaches an ECR + ECS deploy policy to it;
your existing trust policy decides who may assume it, this decides what they can
then do.

### 4. Wire up GitHub

```bash
terraform output -json github_actions_variables
```

In the repo: **Settings → Environments → New environment → `development`**.
Add these as *environment variables* (not secrets — none are sensitive):

| Variable | Where it comes from |
|---|---|
| `AWS_ROLE_ARN` | from the output above — the full `arn:aws:iam::<account>:role/GitHubActions-FTS-Dev`, not the bare role name |
| `AWS_REGION` | `us-west-1` |
| `ECR_REPOSITORY` | from the output above |
| `ECS_CLUSTER` | from the output above |
| `ECS_SERVICE` | from the output above |
| `ECS_TASK_FAMILY` | from the output above |
| `ECS_CONTAINER_NAME` | `venue-service` |
| `SERVICE_URL` | `terraform output service_url` |

Leave `development` without required reviewers. Save those for `production`.

### 5. Deploy

Push to `develop`, or run **Deploy to Dev** manually from the Actions tab. The
workflow tests, builds, pushes, rolls the ECS service, waits for it to report
healthy, and then curls `/api/v1/venues/nearby` before it calls the run green.

## How the pipeline is wired

`ci.yml` is the gate — it runs on every push and PR, and `deploy-dev.yml` calls
it via `workflow_call` rather than duplicating it, so a deploy can never outrun
a failing test suite.

`deploy-dev.yml` then:

1. Assumes the AWS role via OIDC. No long-lived keys exist anywhere.
2. Builds and pushes `dev-<short-sha>` and `dev-latest`, with BuildKit layer
   caching in the Actions cache. The immutable SHA tag is what gets deployed;
   `dev-latest` is a convenience for pulling locally.
3. Scans the image with Trivy — **report-only**. Look at what it finds, then
   set `exit-code: '1'` once you're willing to have it block a deploy.
4. Pulls the *live* task definition from ECS, swaps only the image, and
   registers a new revision. Terraform owns the definition's shape; CI owns the
   image. That's why the ECS service has
   `lifecycle { ignore_changes = [task_definition] }` — without it, the next
   `terraform apply` would roll dev back to the placeholder image.
5. Waits for ECS to report the deployment stable. Combined with the service's
   deployment circuit breaker, a failed rollout auto-reverts, so a red build
   means dev is still serving the previous image rather than broken.

## Operating it

```bash
# tail application logs
aws logs tail /ecs/fts-venue-service-dev --follow --region us-west-1

# what's actually running
aws ecs describe-services --cluster fts-venue-service-dev-cluster \
  --services fts-venue-service-dev --region us-west-1 \
  --query 'services[0].{running:runningCount,desired:desiredCount,taskDef:taskDefinition}'

# read the database password if you need to connect by hand
aws secretsmanager get-secret-value \
  --secret-id "$(terraform -chdir=infra/envs/dev output -raw db_secret_arn)" \
  --query SecretString --output text
```

RDS is in a private subnet, so connecting from your laptop means a bastion or
SSM port-forwarding — deliberately, so nothing on the public internet can reach
the database directly.

## Known gaps

Not oversights — deliberate deferrals, listed so they don't become surprises:

- **HTTP only.** No ACM certificate or HTTPS listener, because dev has no domain
  yet. Add `aws_acm_certificate` plus a `:443` listener when it does.
- **No Spring Security.** Finding S-01 from the code review still stands: the
  write endpoints are anonymous. `allowed_ingress_cidrs` narrowed to your own IP
  is the interim mitigation, and it's a variable for exactly that reason.
- **Terraform runs from your laptop.** Fine for one person. Move plan/apply into
  Actions with a separate, more privileged OIDC role when someone else joins.
- **No observability stack.** Dev sets trace sampling to 0 because no collector
  is deployed. That's why nothing spams connection errors.
