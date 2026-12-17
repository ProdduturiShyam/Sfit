// FILE: frontend/src/api/chatbot.js
import { API_BASE_URL, getUserAuthHeaders } from './index';

/**
 * Send a message to SFit AI Assistant Chatbot API using native fetch
 */
export const sendChatMessage = async ({ message, cart = [], userMeasurements = {}, currentProduct = null }) => {
  try {
    const response = await fetch(`${API_BASE_URL}/chatbot`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...getUserAuthHeaders()
      },
      body: JSON.stringify({
        message,
        cart,
        userMeasurements,
        currentProduct
      })
    });

    if (!response.ok) {
      throw new Error(`HTTP error status: ${response.status}`);
    }

    return await response.json();
  } catch (error) {
    console.error('API Error sendChatMessage:', error);
    return {
      success: false,
      text: "I'm currently unable to reach the backend server. You can explore our shirts catalog or try on garments directly!",
      quickReplies: ["Show shirts under ₹1000", "Find my size in CM"]
    };
  }
};
