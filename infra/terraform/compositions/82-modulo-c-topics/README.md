# Module C Kafka topics

This composition creates the eleven Module C topics from the single catalogue in \`../../modules/modulo-c-catalog\`. It consumes the broker; it never creates Kafka infrastructure.

QA uses the 62-brokers single-node Kafka listener on port 9092 with no TLS or authentication and replication factor one. Production uses the shared MSK TLS/IAM listener on port 9098, replication factor three and the Kafka provider's AWS IAM authentication. The production Terraform runner must have the approved Kafka cluster/topic administration permissions; the provider uses its AWS credential chain unless kafka_iam_role_arn is supplied.

Use separate QA and production backend keys. Production does not reuse QA topics or broker endpoints.

Run \`terraform init\`, \`terraform plan -var-file=prod.tfvars\`, review the topic diff, and apply only after the shared MSK cluster and IAM policy are ready. Do not store static Kafka passwords.
