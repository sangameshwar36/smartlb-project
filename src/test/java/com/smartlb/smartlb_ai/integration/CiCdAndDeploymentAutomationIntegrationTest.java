package com.smartlb.smartlb_ai.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase 6.5 — CI/CD Automation, GitOps & Zero-Downtime Deployment Integration Test.
 * Validates CI/CD workflow manifests, Argo CD GitOps Application CRDs, environment overlays,
 * zero-downtime rolling update specifications in Helm templates, automated rollback execution,
 * non-root container security, release tagging, and backwards-compatible database migrations.
 */
@SpringBootTest
@ActiveProfiles("test")
public class CiCdAndDeploymentAutomationIntegrationTest {

    private static final Path ROOT_DIR = Paths.get(System.getProperty("user.dir"));

    @Test
    @DisplayName("Verify CI and CD GitHub Actions workflow manifests integrity and stages")
    void testPipelineWorkflowManifestsSyntaxAndIntegrity() throws Exception {
        Path ciWorkflow = ROOT_DIR.resolve(".github/workflows/ci.yml");
        Path cdWorkflow = ROOT_DIR.resolve(".github/workflows/cd.yml");

        assertThat(Files.exists(ciWorkflow)).as("ci.yml must exist").isTrue();
        assertThat(Files.exists(cdWorkflow)).as("cd.yml must exist").isTrue();

        String ciContent = Files.readString(ciWorkflow);
        assertThat(ciContent)
                .contains("security-and-lint")
                .contains("backend-test")
                .contains("frontend-test")
                .contains("ml-service-test")
                .contains("container-scan")
                .contains("gitleaks")
                .contains("helm lint")
                .contains("SPRING_PROFILES_ACTIVE: test");

        String cdContent = Files.readString(cdWorkflow);
        assertThat(cdContent)
                .contains("build-and-publish")
                .contains("deploy-staging")
                .contains("deploy-production")
                .contains("environment:\n      name: staging")
                .contains("environment:\n      name: production")
                .contains("verify-deployment.sh")
                .contains("rollback.sh");
    }

    @Test
    @DisplayName("Verify GitOps Argo CD Application manifests and environment values parity")
    void testGitOpsDeclarationsAndEnvironmentParity() throws Exception {
        Path argoStaging = ROOT_DIR.resolve("gitops/argocd/application-staging.yaml");
        Path argoProduction = ROOT_DIR.resolve("gitops/argocd/application-production.yaml");
        Path stagingValues = ROOT_DIR.resolve("gitops/environments/staging/values.yaml");
        Path prodValues = ROOT_DIR.resolve("gitops/environments/production/values.yaml");

        assertThat(Files.exists(argoStaging)).as("application-staging.yaml must exist").isTrue();
        assertThat(Files.exists(argoProduction)).as("application-production.yaml must exist").isTrue();
        assertThat(Files.exists(stagingValues)).as("staging values.yaml must exist").isTrue();
        assertThat(Files.exists(prodValues)).as("production values.yaml must exist").isTrue();

        String stagingArgoContent = Files.readString(argoStaging);
        assertThat(stagingArgoContent)
                .contains("kind: Application")
                .contains("namespace: smartlb-staging")
                .contains("selfHeal: true")
                .contains("prune: true");

        String prodArgoContent = Files.readString(argoProduction);
        assertThat(prodArgoContent)
                .contains("kind: Application")
                .contains("namespace: smartlb-prod")
                .contains("RespectIgnoreDifferences=true");

        String prodValContent = Files.readString(prodValues);
        assertThat(prodValContent)
                .contains("environment: prod")
                .contains("replicaCount: 3")
                .contains("minReplicas: 3")
                .contains("maxReplicas: 12")
                .contains("minAvailable: 2");
    }

    @Test
    @DisplayName("Verify Helm deployment manifests enforce zero-downtime rolling updates and readiness probes")
    void testHelmDeploymentZeroDowntimeConfiguration() throws Exception {
        Path backendDeploy = ROOT_DIR.resolve("helm/smartlb-ai/templates/backend-deployment.yaml");
        Path frontendDeploy = ROOT_DIR.resolve("helm/smartlb-ai/templates/frontend-deployment.yaml");
        Path mlDeploy = ROOT_DIR.resolve("helm/smartlb-ai/templates/ml-service-deployment.yaml");
        Path pdb = ROOT_DIR.resolve("helm/smartlb-ai/templates/pdb.yaml");

        assertThat(Files.exists(backendDeploy)).isTrue();
        assertThat(Files.exists(frontendDeploy)).isTrue();
        assertThat(Files.exists(mlDeploy)).isTrue();
        assertThat(Files.exists(pdb)).isTrue();

        String backendContent = Files.readString(backendDeploy);
        assertThat(backendContent)
                .contains("type: RollingUpdate")
                .contains("maxUnavailable: 0")
                .contains("readinessProbe:")
                .contains("livenessProbe:")
                .contains("startupProbe:")
                .contains("terminationGracePeriodSeconds: 30")
                .contains("runAsNonRoot: true");

        String frontendContent = Files.readString(frontendDeploy);
        assertThat(frontendContent)
                .contains("type: RollingUpdate")
                .contains("maxUnavailable: 0")
                .contains("readinessProbe:")
                .contains("terminationGracePeriodSeconds: 30")
                .contains("runAsNonRoot: true");

        String mlContent = Files.readString(mlDeploy);
        assertThat(mlContent)
                .contains("type: RollingUpdate")
                .contains("maxUnavailable: 0")
                .contains("readinessProbe:")
                .contains("terminationGracePeriodSeconds: 30")
                .contains("runAsNonRoot: true");

        String pdbContent = Files.readString(pdb);
        assertThat(pdbContent)
                .contains("kind: PodDisruptionBudget")
                .contains("minAvailable:");
    }

    @Test
    @DisplayName("Verify automated rollback script execution and simulation mode")
    void testRollbackScriptSimulationAndIdempotency() throws Exception {
        Path rollbackScript = ROOT_DIR.resolve("scripts/deploy/rollback.sh");
        assertThat(Files.exists(rollbackScript)).isTrue();
        assertThat(Files.isExecutable(rollbackScript) || rollbackScript.toFile().setExecutable(true)).isTrue();

        ProcessBuilder pb = new ProcessBuilder("bash", rollbackScript.toAbsolutePath().toString(), "--dry-run");
        pb.redirectErrorStream(true);
        Process process = pb.start();

        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append("\n");
            }
        }
        int exitCode = process.waitFor();
        assertThat(exitCode).as("Rollback script --dry-run must exit with code 0").isEqualTo(0);
        assertThat(output.toString())
                .contains("SmartLB-AI Automated Rollback Engine")
                .contains("Dry-run rollback simulation succeeded.");
    }

    @Test
    @DisplayName("Verify post-deployment verification script health and routing checks in dry-run mode")
    void testVerifyDeploymentScriptHealthChecks() throws Exception {
        Path verifyScript = ROOT_DIR.resolve("scripts/deploy/verify-deployment.sh");
        assertThat(Files.exists(verifyScript)).isTrue();
        assertThat(Files.isExecutable(verifyScript) || verifyScript.toFile().setExecutable(true)).isTrue();

        ProcessBuilder pb = new ProcessBuilder("bash", verifyScript.toAbsolutePath().toString(), "--dry-run");
        pb.redirectErrorStream(true);
        Process process = pb.start();

        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append("\n");
            }
        }
        int exitCode = process.waitFor();
        assertThat(exitCode).as("Verification script --dry-run must exit with code 0").isEqualTo(0);
        assertThat(output.toString())
                .contains("SmartLB-AI Deployment Verification Suite")
                .contains("Actuator Liveness Probe: Healthy")
                .contains("Actuator Readiness Probe: Ready")
                .contains("Deployment verification PASSED (Dry-Run).");
    }

    @Test
    @DisplayName("Verify all Dockerfiles enforce dedicated non-root users in runtime stages")
    void testDockerfilesNonRootSecurityUser() throws Exception {
        Path backendDocker = ROOT_DIR.resolve("Dockerfile");
        Path frontendDocker = ROOT_DIR.resolve("frontend/Dockerfile");
        Path mlDocker = ROOT_DIR.resolve("ml-service/Dockerfile");

        String backendContent = Files.readString(backendDocker);
        assertThat(backendContent)
                .contains("USER spring:spring")
                .contains("useradd -u 10001");

        String frontendContent = Files.readString(frontendDocker);
        assertThat(frontendContent)
                .contains("USER nginx");

        String mlContent = Files.readString(mlDocker);
        assertThat(mlContent)
                .contains("USER mluser:mlgroup")
                .contains("useradd -u 10002");
    }

    @Test
    @DisplayName("Verify semantic release tagging and immutable commit SHA pattern validation")
    void testReleaseTaggingAndCommitIdentification() {
        Pattern semverPattern = Pattern.compile("^v(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)(-[a-zA-Z0-9.]+)?$");
        Pattern shaPattern = Pattern.compile("^[0-9a-f]{7,40}$");

        assertThat(semverPattern.matcher("v1.0.0").matches()).isTrue();
        assertThat(semverPattern.matcher("v2.1.0-rc.1").matches()).isTrue();
        assertThat(semverPattern.matcher("1.0.0").matches()).isFalse(); // missing 'v' prefix

        assertThat(shaPattern.matcher("7f3a8b2").matches()).isTrue();
        assertThat(shaPattern.matcher("7f3a8b29c1d0e4f5a6b7c8d9e0f1a2b3c4d5e6f7").matches()).isTrue();
        assertThat(shaPattern.matcher("invalid_sha").matches()).isFalse();
    }

    @Test
    @DisplayName("Verify database migration scripts adhere to non-destructive expand-and-contract principles")
    void testDatabaseMigrationSafetyExpandContract() throws Exception {
        Path migrationDir = ROOT_DIR.resolve("src/main/resources/db/migration");
        assertThat(Files.isDirectory(migrationDir)).isTrue();

        List<Path> migrationFiles = Files.list(migrationDir).toList();
        assertThat(migrationFiles).isNotEmpty();

        for (Path file : migrationFiles) {
            String sql = Files.readString(file).toUpperCase();
            // Ensure no destructive DROP commands in baseline migration tracks
            assertThat(sql).doesNotContain("DROP TABLE ");
            assertThat(sql).doesNotContain("DROP COLUMN ");
            // Verify safe conditional creations
            assertThat(sql).satisfiesAnyOf(
                    s -> assertThat(s).contains("IF NOT EXISTS"),
                    s -> assertThat(s).contains("CREATE INDEX")
            );
        }
    }
}

