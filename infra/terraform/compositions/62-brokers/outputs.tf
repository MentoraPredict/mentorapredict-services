output "nlb_dns_name" { value = module.brokers.nlb_dns_name }
output "nlb_security_group_id" { value = module.brokers.nlb_security_group_id }
output "kafka_security_group_id" {
  description = "Same group as nlb_security_group_id. Module C reads it under this name."
  value       = module.brokers.nlb_security_group_id
}
output "kafka_bootstrap_servers" { value = module.brokers.kafka_bootstrap_servers }
output "rabbitmq_address" { value = module.brokers.rabbitmq_address }
output "eureka_url" { value = module.brokers.eureka_url }
output "instance_ids" { value = module.brokers.instance_ids }
output "data_volume_ids" { value = module.brokers.data_volume_ids }
