import React from 'react';
import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, useLocation } from 'react-router-dom';
import Navbar from '../components/Navbar';
import ProgressStepper from '../components/ProgressStepper';
import UrlGarmentExtractor from '../components/UrlGarmentExtractor';
import FitResult from '../pages/FitResult';
import { TryOnProvider } from '../context/TryOnContext';
import { AuthProvider } from '../context/AuthContext';
import { setAdminAuthToken } from '../api';
import { expectNoA11yViolations } from '../test/setup';

function CurrentPath() {
  const { pathname } = useLocation();
  return <span data-testid="current-path">{pathname}</span>;
}

describe('4-Step Studio UI Cleanup', () => {
  it('Navbar hides the admin link, AI FASHION badge, Sign In, Orders, and Bag', async () => {
    const { container } = render(
      <MemoryRouter>
        <AuthProvider><Navbar /></AuthProvider>
      </MemoryRouter>
    );

    expect(screen.getByText('SFit')).toBeInTheDocument();
    expect(screen.getByText('AI Virtual Try-On for Clothes')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Garment Catalog/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Try-On Studio/i })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Admin|Premium/i })).not.toBeInTheDocument();

    expect(screen.queryByText(/AI FASHION/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Sign In/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Bag/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Orders/i)).not.toBeInTheDocument();

    await expectNoA11yViolations(container);
  });

  it('Navbar hides Try-On Studio on admin routes', () => {
    render(
      <MemoryRouter initialEntries={['/admin']}>
        <AuthProvider><Navbar /></AuthProvider>
      </MemoryRouter>
    );

    expect(screen.queryByRole('link', { name: /Try-On Studio|Studio/i })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Garment Catalog/i })).toBeInTheDocument();
  });

  it('Navbar offers logout for an admin session and clears the token', async () => {
    const user = userEvent.setup();
    setAdminAuthToken('test-admin-token');

    render(
      <MemoryRouter initialEntries={['/admin']}>
        <AuthProvider>
          <Navbar />
          <CurrentPath />
        </AuthProvider>
      </MemoryRouter>
    );

    await user.click(screen.getByRole('button', { name: /Log out/i }));

    expect(screen.getByTestId('current-path')).toHaveTextContent('/admin/login');
    expect(window.sessionStorage.getItem('sfit-admin-token')).toBeNull();
  });

  it('ProgressStepper renders 4 try-on steps without Checkout', async () => {
    const { container } = render(
      <MemoryRouter>
        <ProgressStepper activeStep={1} />
      </MemoryRouter>
    );

    expect(screen.getAllByText(/Select Outfit/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/Photo Capture/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/AI Fitting/i).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/Fit Analysis/i).length).toBeGreaterThan(0);
    expect(screen.queryByText(/Checkout/i)).not.toBeInTheDocument();

    await expectNoA11yViolations(container);
  });

  it('ProgressStepper navigates to completed steps but does not allow skipping ahead', async () => {
    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={['/fitting']}>
        <ProgressStepper activeStep={3} />
        <CurrentPath />
      </MemoryRouter>
    );

    expect(screen.getByRole('button', { name: 'Go to Select Outfit' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Go to Photo Capture' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Go to Fit Analysis' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Go to Photo Capture' }));

    expect(screen.getByTestId('current-path')).toHaveTextContent('/capture');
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
