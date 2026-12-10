output "vault_name" {
  value = aws_backup_vault.this.name
}

output "copy_vault_name" {
  value = one([for vault in aws_backup_vault.copy : vault.name])
}
