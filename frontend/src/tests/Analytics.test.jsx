import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import Analytics from '../pages/Analytics';
import * as AuthContext from '../context/AuthContext';

describe('Analytics Page Component', () => {
  it('renders prompt when no tenant is active', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: null,
    });

    render(<Analytics />);
    expect(screen.getByText('Select an active tenant to view analytics.')).not.toBeNull();
  });

  it('renders analytics tabs and controls when tenant is active', () => {
    vi.spyOn(AuthContext, 'useAuth').mockReturnValue({
      activeTenant: { id: 1, name: 'Acme Corp' },
    });

    render(<Analytics />);
    expect(screen.getByText('Distributed Observability & Analytics')).not.toBeNull();
    expect(screen.getByText('Traffic Analytics')).not.toBeNull();
    expect(screen.getByText('Performance & Percentiles')).not.toBeNull();
    expect(screen.getByText('Incident Timeline')).not.toBeNull();
  });
});

