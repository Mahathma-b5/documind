# Deployment

This is the target layout on AWS. It is not applied from this repository. There is no Terraform stack here.

## Runtime

- Two ECS Fargate services: one for the Spring Boot API and one for the Next.js standalone server.
- One Application Load Balancer in front of both. Path rules send `/api/*` and `/actuator/*` to the API and everything else to the frontend. The browser then sees one origin, so the httpOnly cookie is sent on API calls without cross-site cookie rules.
- RDS for PostgreSQL with the `pgvector` extension enabled on the database. The API's Flyway migration `V2__enable_pgvector` runs `CREATE EXTENSION IF NOT EXISTS vector`. The DB parameter group and the account must allow that extension.
- Amazon ECR holds the two images that CI already builds (`documind-backend` and `documind-frontend`).
- Secrets Manager holds `JWT_SECRET` and the database username and password. The task definitions inject them as environment variables. They are not baked into images.
- The API task role is allowed to call Bedrock and nothing else it does not need. The actions are `bedrock:InvokeModel` and `bedrock:InvokeModelWithResponseStream` on the embedding model and the chat inference profile. No access keys on the task. The SDK uses the default credential chain, which on Fargate is this role.
- The frontend task has no AWS permissions. It only serves the UI. `NEXT_PUBLIC_API_URL` is the public origin (the load balancer), because the browser calls the API.

`COOKIE_SECURE` should be `true` behind the load balancer. `FRONTEND_ORIGIN` is that same public origin.

## Bedrock setup

1. In the Bedrock console, open model access and submit the use-case form for the models you will call. Access is not on until that form is approved.
2. Use an inference profile id, not only the raw foundation-model id, when the account requires cross-region inference. The profile id looks like `us.amazon.nova-lite-v1:0`. The default chat id in `application-bedrock.yml` is that kind of id and can be replaced with `BEDROCK_CHAT_MODEL`.
3. Embeddings use `amazon.titan-embed-text-v2:0`. The API does not send a dimensions field. Titan's default output is 1024, which matches the `vector(1024)` column.
4. Run the API in the same region as the models, and set `AWS_REGION` to that region. A profile in another region will fail the call.
5. Turn the API on with `SPRING_PROFILES_ACTIVE=bedrock` only. Do not combine it with `local-fake`.
6. If any documents were embedded with `local-fake`, delete them and upload them again. The two sets of vectors are not comparable.

## Cost drivers

Prices change and are not listed here. The bill is driven by:

- Fargate task size and how many tasks stay running.
- The Application Load Balancer, including the hours it runs and the amount of traffic.
- RDS instance size, storage, and backups.
- Bedrock, per embedding request and per chat token, for the models you enable.
- ECR storage for images.
- Secrets Manager, per secret.
- Data transfer out of the VPC.

No dollar amounts are stated because this environment has not recorded a bill.
