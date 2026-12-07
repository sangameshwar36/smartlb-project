# SmartLB-AI: Database Backup & Disaster Recovery Guide

## 1. Operational Recovery Targets
- **Recovery Point Objective (RPO)**: $\le 1$ hour (maximum acceptable data loss window).
- **Recovery Time Objective (RTO)**: $\le 15$ minutes (maximum acceptable downtime to restore service).

---

## 2. Neon PostgreSQL Architecture & Native DR
SmartLB-AI utilizes Neon PostgreSQL, providing:
1. **Continuous WAL Archiving & Point-In-Time Recovery (PITR)**:
   - Neon automatically streams and retains write-ahead logs (WAL).
   - Instant restore to any second within the retention window without manual dump restores.
2. **Instant Branching**:
   - Zero-copy database branching for safe staging and dry-run migration validation.
   - If a deployment migration fails, the main branch can be pinned or rolled back in seconds.

---

## 3. Automated Dump Backup & Retention Procedures

### Automated Backup Script
Run the automated backup script to create an encrypted, compressed dump with SHA-256 integrity verification:
```bash
./scripts/db/backup.sh
```

### Features:
- Format: PostgreSQL Custom format (`-Fc`) with maximum compression.
- Checksums: SHA-256 checksum generated alongside each dump archive (`.dump.sha256`).
- Retention: Backups older than 14 days (`BACKUP_RETENTION_DAYS`) are automatically pruned.
- Security: Credentials read exclusively from environment variables or `.pgpass`.

---

## 4. Database Restoration Procedure

### Restoration Steps:
1. Identify the target dump archive:
   ```bash
   ls -la backups/
   ```
2. Execute the safe restoration script:
   ```bash
   ./scripts/db/restore.sh backups/smartlb_db_backup_<timestamp>.dump
   ```
3. Verification:
   - Check that all tables and sequences are present.
   - Run `./scripts/deploy/verify-deployment.sh` to confirm database connectivity.

---

## 5. Multi-Region Failover & Evacuation

When an entire cloud region suffers an outage:
1. **Automated GTM Failover**: `GlobalFailoverService` detects 3 consecutive health check failures and diverts traffic to the secondary region within 15 seconds.
2. **Manual Evacuation**: In case of planned regional decommissioning or major cloud provider incidents, trigger immediate evacuation:
   ```bash
   curl -X POST https://api.smartlb.net/api/v1/admin/failover/manual \
     -H "Authorization: Bearer $ADMIN_JWT" \
     -H "Content-Type: application/json" \
     -d '{"sourceRegionId": "us-east-1", "targetRegionId": "eu-central-1", "reason": "Cloud provider outage"}'
   ```
3. **Failback Procedure**:
   Once the source region is certified healthy and stable, reverse the failover:
   ```bash
   curl -X POST https://api.smartlb.net/api/v1/admin/failover/{failoverId}/reverse \
     -H "Authorization: Bearer $ADMIN_JWT"
   ```
4. For detailed multi-region operational parameters, see [docs/MULTI_REGION.md](file:///Users/diddelasangameshwar/Downloads/smartlb-ai/docs/MULTI_REGION.md).

