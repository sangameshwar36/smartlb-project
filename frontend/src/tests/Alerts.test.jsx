import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import Alerts from '../pages/Alerts';
import * as AuthContext from '../context/AuthContext';

describe('Alerts Page Component', () => {
  it('renders prompt when no tenant is active', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: null,
    });

    render(<Alerts />);
    expect(screen.getByText('Select an active tenant to view alerts.')).not.toBeNull();
  });

  it('renders alerts header and filter dropdowns when tenant is active', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: { id: 1, name: 'Acme Corp' },
    });

    render(<Alerts />);
    expect(screen.getByText('Operational Alerts & Deduplication Center')).not.toBeNull();
    expect(screen.getByText('All Statuses')).not.toBeNull();
    expect(screen.getByText('All Severities')).not.toBeNull();
  });
});

