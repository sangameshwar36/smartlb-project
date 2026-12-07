package com.smartlb.smartlb_ai.service.domain;

import java.util.List;

/**
 * Looks up DNS TXT records for a fully qualified name.
 *
 * <p>Abstracted behind an interface so domain ownership checks can be tested
 * without real DNS, and so deployments can swap in a different resolver.
 */
public interface DnsTxtResolver {

    /**
     * Return the TXT record strings published at {@code name}, with surrounding quotes removed.
     *
     * @param name fully qualified DNS name, e.g. {@code _smartlb-challenge.shop.acme.com}
     * @param timeoutMs lookup timeout in milliseconds
     * @return the TXT values, or an empty list if the name has none or cannot be resolved
     */
    List<String> lookupTxt(String name, int timeoutMs);
}
