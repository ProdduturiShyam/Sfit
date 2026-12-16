import React from 'react';
import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Navbar from '../components/Navbar';
import ProgressStepper from '../components/ProgressStepper';
import UrlGarmentExtractor from '../components/UrlGarmentExtractor';
import FitResult from '../pages/FitResult';
import { TryOnProvider } from '../context/TryOnContext';
import { expectNoA11yViolations } from '../test/setup';

describe('4-Step Studio UI Cleanup', () => {
  it('Navbar hides AI FASHION badge, Sign In, Orders, and Bag', async () => {
    const { container } = render(
      <MemoryRouter>
        <Navbar />
      </MemoryRouter>
    );

    expect(screen.getByText('SFit')).toBeInTheDocument();
    expect(screen.getByText('AI Virtual Try-On for Clothes')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Garment Catalog/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Try-On Studio/i })).toBeInTheDocument();

    expect(screen.queryByText(/AI FASHION/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Sign In/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Bag/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Orders/i)).not.toBeInTheDocument();

    await expectNoA11yViolations(container);
  });

  it('ProgressStepper renders 4 try-on steps without Checkout', async () => {
    const { container } = render(<ProgressStepper activeStep={1} />);

    expect(screen.getAllByText(/Select Outfit/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/Photo Capture/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/AI Fitting/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/Fit Analysis/i).length).toBeGreaterThan(0);
    expect(screen.queryByText(/Checkout/i)).not.toBeInTheDocument();

    await expectNoA11yViolations(container);
  });

  it('UrlGarmentExtractor omits Try sample URL chips', () => {
    render(
      <MemoryRouter>
        <TryOnProvider>
          <UrlGarmentExtractor />
        </TryOnProvider>
      </MemoryRouter>
    );

    expect(screen.queryByText(/Try sample/i)).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Myntra Shirt' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Amazon Top' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'AJIO Outfit' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Zara Dress' })).not.toBeInTheDocument();
  });

  it('FitResult shows Try Another Outfit instead of Bag & Checkout CTA', () => {
    render(
      <MemoryRouter>
        <TryOnProvider>
          <FitResult />
        </TryOnProvider>
      </MemoryRouter>
    );

    expect(screen.getByRole('button', { name: /Try Another Outfit/i })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Add Size .* to Bag/i })).not.toBeInTheDocument();
    expect(screen.queryByText(/Checkout/i)).not.toBeInTheDocument();
  });
});
