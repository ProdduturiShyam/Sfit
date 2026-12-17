import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import ChatbotWidget from '../components/ChatbotWidget';
import { TryOnProvider } from '../context/TryOnContext';
import { ChatProvider } from '../context/ChatContext';
import { expectNoA11yViolations } from '../test/setup';
import * as chatbotApi from '../api/chatbot';

vi.mock('../api/chatbot', () => ({
  sendChatMessage: vi.fn()
}));

describe('ChatbotWidget', () => {
  it('does not render on admin routes', () => {
    render(
      <MemoryRouter initialEntries={['/admin']}>
        <TryOnProvider>
          <ChatProvider>
            <ChatbotWidget />
          </ChatProvider>
        </TryOnProvider>
      </MemoryRouter>
    );

    expect(screen.queryByRole('button', { name: /SFit Fashion Assistant/i })).not.toBeInTheDocument();
  });

  it('opens accessible dialog, renders bold text without XSS injection, and closes on Escape', async () => {
    const user = userEvent.setup();
    chatbotApi.sendChatMessage.mockResolvedValue({
      success: true,
      text: 'Result for **<img src=x onerror=alert(1)>**',
      quickReplies: []
    });

    const { container } = render(
      <MemoryRouter>
        <TryOnProvider>
          <ChatProvider>
            <ChatbotWidget />
          </ChatProvider>
        </TryOnProvider>
      </MemoryRouter>
    );

    const openBtn = screen.getByRole('button', { name: /SFit Fashion Assistant/i });
    await user.click(openBtn);

    const dialog = await screen.findByRole('dialog', { name: /SFit AI Stylist/i });
    expect(dialog).toBeInTheDocument();

    const input = screen.getByLabelText(/Ask SFit Stylist/i);
    await user.type(input, '<img src=x onerror=alert(1)>');
    await user.click(screen.getByRole('button', { name: /Send message/i }));

    const matches = await screen.findAllByText(/<img src=x onerror=alert\(1\)>/);
    expect(matches.length).toBeGreaterThanOrEqual(2);
    // Ensure no rogue <img> element was injected into DOM
    expect(dialog.querySelector('img[src="x"]')).toBeNull();

    await expectNoA11yViolations(container);

    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  });
});
