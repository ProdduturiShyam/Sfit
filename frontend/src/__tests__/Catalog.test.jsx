import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import Catalog from '../pages/Catalog';
import { TryOnProvider } from '../context/TryOnContext';
import { expectNoA11yViolations } from '../test/setup';
import * as api from '../api';

vi.mock('../api', async () => {
  const actual = await vi.importActual('../api');
  return {
    ...actual,
    getProducts: vi.fn()
  };
});

describe('Catalog Page', () => {
  beforeEach(() => {
    api.getProducts.mockResolvedValue({
      success: true,
      count: 2,
      products: [
        {
          id: 'p1',
          name: 'HIGHLANDER Navy Shirt',
          brand: 'HIGHLANDER',
          gender: 'Men',
          category: "Men's Shirts",
          price: 599,
          mrp: 1499,
          rating: 4.3,
          description: 'Classic navy cotton shirt',
          sizes: ['M', 'L'],
          image: 'https://pngimg.com/uploads/dress_shirt/dress_shirt_PNG8117.png'
        },
        {
          id: 'p2',
          name: 'Zara Satin Wrap Top',
          brand: 'Zara',
          gender: 'Women',
          category: "Women's Tops",
          price: 2290,
          mrp: 3290,
          rating: 4.9,
          description: 'Partywear satin wrap top',
          sizes: ['S', 'M'],
          image: 'https://pngimg.com/uploads/tshirt/tshirt_PNG5449.png'
        }
      ]
    });
  });

  it('renders products and filters by collection and search', async () => {
    const user = userEvent.setup();
    const { container } = render(
      <MemoryRouter>
        <TryOnProvider>
          <Catalog />
        </TryOnProvider>
      </MemoryRouter>
    );

    expect(await screen.findByText('HIGHLANDER Navy Shirt')).toBeInTheDocument();
    expect(screen.getByText('Zara Satin Wrap Top')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: "Women's Tops" }));
    await waitFor(() => {
      expect(screen.queryByText('HIGHLANDER Navy Shirt')).not.toBeInTheDocument();
      expect(screen.getByText('Zara Satin Wrap Top')).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /All Collections/i }));
    const searchInput = screen.getByLabelText('Search garments');
    await user.type(searchInput, 'Navy');
    expect(screen.getByText('HIGHLANDER Navy Shirt')).toBeInTheDocument();
    expect(screen.queryByText('Zara Satin Wrap Top')).not.toBeInTheDocument();

    await user.clear(searchInput);
    await expectNoA11yViolations(container);
  });
});
