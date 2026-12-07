package com.smartlb.smartlb_ai.service.domain;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;

/**
 * {@link DnsTxtResolver} backed by the JDK's built-in JNDI DNS provider,
 * using the host's configured system resolvers.
 */
@Component
@Slf4j
public class JndiDnsTxtResolver implements DnsTxtResolver {

    @Override
    public List<String> lookupTxt(String name, int timeoutMs) {
        Hashtable<String, String> env = new Hashtable<>();
        env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
        env.put("com.sun.jndi.dns.timeout.initial", String.valueOf(Math.max(500, timeoutMs)));
        env.put("com.sun.jndi.dns.timeout.retries", "1");

        DirContext ctx = null;
        try {
            ctx = new InitialDirContext(env);
            Attributes attributes = ctx.getAttributes("dns:///" + name, new String[] {"TXT"});
            Attribute txt = attributes.get("TXT");
            List<String> values = new ArrayList<>();
            if (txt == null) {
                return values;
            }
            NamingEnumeration<?> all = txt.getAll();
            while (all.hasMore()) {
                Object value = all.next();
                if (value != null) {
                    values.add(unquote(value.toString()));
                }
            }
            return values;
        } catch (NamingException e) {
            // NXDOMAIN, no TXT record, or resolver failure: all mean "not verified".
            log.debug("TXT lookup for {} returned no usable result: {}", name, e.getMessage());
            return List.of();
        } finally {
            if (ctx != null) {
                try {
                    ctx.close();
                } catch (NamingException ignored) {
                    // nothing useful to do
                }
            }
        }
    }

    /**
     * JNDI returns each TXT record as its quoted character-strings, e.g. {@code "abc" "def"}.
     * Join the strings and drop the quotes, as DNS defines one TXT value split into chunks.
     */
    static String unquote(String raw) {
        String trimmed = raw.trim();
        if (!trimmed.contains("\"")) {
            return trimmed;
        }
        StringBuilder out = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '\\' && i + 1 < trimmed.length()) {
                out.append(trimmed.charAt(++i));
            } else if (c == '"') {
                inQuotes = !inQuotes;
            } else if (inQuotes) {
                out.append(c);
            }
        }
        return out.toString();
    }
}
