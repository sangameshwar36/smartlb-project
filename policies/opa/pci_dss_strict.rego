package smartlb.compliance.pci_dss

import future.keywords.in

default allow = false

allow {
    count(violation) == 0
}

# PCI-DSS Req 4.2: Ingress must terminate TLS with strict TLS 1.3
violation[msg] {
    input.kind == "Ingress"
    not input.spec.tls
    msg := "Ingress must configure TLS termination (PCI-DSS Req 4.2)"
}

# PCI-DSS Req 1.2: Ingress must not expose plaintext HTTP without automated redirect
violation[msg] {
    input.kind == "Ingress"
    annotations := input.metadata.annotations
    not annotations["alb.ingress.kubernetes.io/ssl-redirect"] == "443"
    not annotations["nginx.ingress.kubernetes.io/ssl-redirect"] == "true"
    msg := "Ingress must enforce SSL redirect to HTTPS (PCI-DSS Req 1.2)"
}

# PCI-DSS Req 6.4: WAF protection must be enabled on public ingress
violation[msg] {
    input.kind == "Ingress"
    annotations := input.metadata.annotations
    not annotations["alb.ingress.kubernetes.io/wafv2-acl-arn"]
    not annotations["cloud.google.com/backend-config"]
    msg := "Public ingress must have WAF policy association (PCI-DSS Req 6.4)"
}

# PCI-DSS Req 2.2: Services must not expose insecure plaintext backend ports (e.g. 80, 23, 21)
insecure_ports := [80, 21, 23, 8080]

violation[msg] {
    input.kind == "Service"
    port := input.spec.ports[_]
    port.targetPort in insecure_ports
    input.metadata.labels["pci-enforced"] == "true"
    msg := sprintf("Service port '%v' targets insecure plaintext port %v under PCI-DSS mode", [port.name, port.targetPort])
}
