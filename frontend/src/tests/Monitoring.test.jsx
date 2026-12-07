import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import Monitoring from '../pages/Monitoring';
import * as AuthContext from '../context/AuthContext';

describe('Monitoring Page Component', () => {
  it('renders prompt when no tenant is active', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: null,
    });

    render(<Monitoring />);
    expect(screen.getByText('Select an active tenant to view monitoring telemetry.')).not.toBeNull();
  });

  it('renders monitoring header and time range selector when tenant is active', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: { id: 1, name: 'Acme Corp' },
    });

    render(<Monitoring />);
    expect(screen.getByText('Telemetry & Observability')).not.toBeNull();
    expect(screen.getByText('Last 1 hour')).not.toBeNull();
  });
});
