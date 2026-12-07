import { describe, it, expect } from 'vitest';

describe('Frontend Input Validation Rules', () => {
  it('validates domain format for website registration', () => {
    const domainRegex = /^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+$/i;

    expect(domainRegex.test('example.com')).toBe(true);
    expect(domainRegex.test('app.smartlb.ai')).toBe(true);
    expect(domainRegex.test('api-service.cloud.internal.net')).toBe(true);

    expect(domainRegex.test('')).toBe(false);
    expect(domainRegex.test('http://example.com')).toBe(false);
    expect(domainRegex.test('example.com:8080')).toBe(false);
    expect(domainRegex.test('example/path')).toBe(false);
    expect(domainRegex.test('singleword')).toBe(false);
  });

  it('validates TCP port boundaries (1 to 65535)', () => {
    const isValidPort = (p) => {
      const port = Number(p);
      return Number.isInteger(port) && port >= 1 && port <= 65535;
    };

    expect(isValidPort(80)).toBe(true);
    expect(isValidPort(443)).toBe(true);
    expect(isValidPort(8080)).toBe(true);
    expect(isValidPort(65535)).toBe(true);

    expect(isValidPort(0)).toBe(false);
    expect(isValidPort(-1)).toBe(false);
    expect(isValidPort(65536)).toBe(false);
    expect(isValidPort(70000)).toBe(false);
    expect(isValidPort('invalid')).toBe(false);
  });

  it('validates server weight range (1 to 100)', () => {
    const isValidWeight = (w) => {
      const weight = Number(w);
      return Number.isInteger(weight) && weight >= 1 && weight <= 100;
    };

    expect(isValidWeight(1)).toBe(true);
    expect(isValidWeight(50)).toBe(true);
    expect(isValidWeight(100)).toBe(true);

    expect(isValidWeight(0)).toBe(false);
    expect(isValidWeight(-5)).toBe(false);
    expect(isValidWeight(101)).toBe(false);
    expect(isValidWeight(500)).toBe(false);
  });

  it('validates tenant slug formatting', () => {
    const slugRegex = /^[a-z0-9-]+$/;

    expect(slugRegex.test('acme-corp')).toBe(true);
    expect(slugRegex.test('prod-1')).toBe(true);

    expect(slugRegex.test('Acme-Corp')).toBe(false);
    expect(slugRegex.test('acme_corp')).toBe(false);
    expect(slugRegex.test('acme corp')).toBe(false);
  });
});
