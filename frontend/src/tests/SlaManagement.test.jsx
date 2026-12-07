import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import SlaManagement from '../pages/SlaManagement';
import * as AuthContext from '../context/AuthContext';

describe('SlaManagement Page Component', () => {
  it('renders prompt when no tenant is active', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: null,
    });

    render(<SlaManagement />);
    expect(screen.getByText('Select an active tenant to manage SLAs.')).not.toBeNull();
  });

  it('renders SLA management header and actions when tenant is active', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: { id: 1, name: 'Acme Corp' },
    });

    render(<SlaManagement />);
    expect(screen.getByText('Service Level Agreement (SLA) Management')).not.toBeNull();
    expect(screen.getByText('Define New SLA')).not.toBeNull();
  });
});

