import React from 'react';
import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import Alert from '../components/Alert';

describe('Alert Component', () => {
  it('renders error alert with message', () => {
    render(<Alert type="error" message="Invalid credentials" />);
    expect(screen.getByText('Invalid credentials')).not.toBeNull();
  });

  it('renders success alert with message', () => {
    render(<Alert type="success" message="Website created successfully" />);
    expect(screen.getByText('Website created successfully')).not.toBeNull();
  });

  it('renders nothing when message is empty', () => {
    const { container } = render(<Alert message="" />);
    expect(container.firstChild).toBeNull();
  });
});
