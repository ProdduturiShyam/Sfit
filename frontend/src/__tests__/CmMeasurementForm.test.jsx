import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import CmMeasurementForm from '../components/CmMeasurementForm';
import { TryOnProvider } from '../context/TryOnContext';
import { expectNoA11yViolations } from '../test/setup';

describe('CmMeasurementForm', () => {
  it('calculates garment size from chest centimeters and binds all labels', async () => {
    const user = userEvent.setup();
    const onSave = vi.fn();

    const { container } = render(
      <TryOnProvider>
        <CmMeasurementForm onSave={onSave} />
      </TryOnProvider>
    );

    const chestInput = screen.getByLabelText(/Chest \/ Bust \(cm\)/i);
    expect(chestInput).toHaveValue(108);

    fireEvent.change(chestInput, { target: { value: '88' } });
    expect(screen.getByText('S')).toBeInTheDocument();

    fireEvent.change(chestInput, { target: { value: '114' } });
    expect(screen.getByText('XL')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Apply 114 cm Measurements/i }));
    expect(onSave).toHaveBeenCalledWith('XL');

    await expectNoA11yViolations(container);
  });
});
