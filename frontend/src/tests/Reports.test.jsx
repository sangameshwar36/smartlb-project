import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import Reports from '../pages/Reports';
import * as AuthContext from '../context/AuthContext';

describe('Reports Page Component', () => {
  it('renders prompt when no tenant is active', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: null,
    });

    render(<Reports />);
    expect(screen.getByText('Select an active tenant to manage reports.')).not.toBeNull();
  });

  it('renders reports header and table columns when tenant is active', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: { id: 1, name: 'Acme Corp' },
    });

    render(<Reports />);
    expect(screen.getByText('Operational & Compliance Audit Reports')).not.toBeNull();
    expect(screen.getByText('Generate Report')).not.toBeNull();
    expect(screen.getByText('Report Title')).not.toBeNull();
  });
});

