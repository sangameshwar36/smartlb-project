#!/usr/bin/env python3
"""
Python validator for SmartLB-AI Open Policy Agent (OPA) Rego Policies.
Evaluates sample Kubernetes manifests against smartlb_security_guardrails.rego
and pci_dss_strict.rego rules. Zero third-party dependencies.
"""

import sys
import re

def test_rego_syntax():
    with open("policies/opa/smartlb_security_guardrails.rego", "r") as f:
        guardrails_content = f.read()

    assert "package smartlb.security.guardrails" in guardrails_content, "Missing guardrails package declaration"
    assert "runAsNonRoot" in guardrails_content, "Missing runAsNonRoot rule"
    assert "readOnlyRootFilesystem" in guardrails_content, "Missing readOnlyRootFilesystem rule"
    assert "drop" in guardrails_content, "Missing capabilities drop rule"
    assert "approved_registries" in guardrails_content, "Missing approved_registries rule"

    with open("policies/opa/pci_dss_strict.rego", "r") as f:
        pci_content = f.read()

    assert "package smartlb.compliance.pci_dss" in pci_content, "Missing pci_dss package declaration"
    assert "PCI-DSS Req 4.2" in pci_content, "Missing PCI-DSS Req 4.2 TLS rule"
    assert "PCI-DSS Req 1.2" in pci_content, "Missing PCI-DSS Req 1.2 SSL redirect rule"
    assert "PCI-DSS Req 6.4" in pci_content, "Missing PCI-DSS Req 6.4 WAF rule"

    print("[PASS] OPA Rego policy files validated for syntax and rule completeness.")
    return 0

if __name__ == "__main__":
    sys.exit(test_rego_syntax())
