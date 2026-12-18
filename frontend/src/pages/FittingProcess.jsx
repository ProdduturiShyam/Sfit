// FILE: frontend/src/pages/FittingProcess.jsx
import React, { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { motion } from 'framer-motion';
import { Cpu, CheckCircle2, Loader2, Sparkles, AlertCircle, RefreshCw, ArrowLeft, Key, ShoppingBag } from 'lucide-react';
import ProgressStepper from '../components/ProgressStepper';
import { useTryOn } from '../context/TryOnContext';
import { processTryOn } from '../api';
import { useAuth } from '../context/AuthContext';

export default function FittingProcess() {
  const navigate = useNavigate();
  const { selectedProduct, capturedImages, userMeasurements, setTryOnResult, clearCapturedImages, setActiveStep } = useTryOn();
  const { token, refreshQuota } = useAuth();
  const currentToken = useRef(token);
  const previousToken = useRef(token);
  const activeRequestController = useRef(null);
  currentToken.current = token;

  const [currentStage, setCurrentStage] = useState(0);
  const [errorMessage, setErrorMessage] = useState(null);
  const [isProcessing, setIsProcessing] = useState(false);
  const requiresPhoto = errorMessage?.toLowerCase().includes('photo') || errorMessage?.toLowerCase().includes('image');
  const requiresProvider = errorMessage?.includes('HF_TOKEN') ||
    errorMessage?.toLowerCase().includes('token');

  const stages = [
    { title: 'Validating Posture & Garment Assets', desc: 'Verifying user photo and garment image input parameters' },
    { title: 'Hugging Face IDM-VTON Initialized', desc: 'Connecting GPU compute node for neural draping' },
    { title: 'Photorealistic AI Diffusion & Draping', desc: 'Synthesizing fabric transfer, lighting gradients & body alignment (~15–30s)' },
    { title: 'Rendering Final Composited Output', desc: 'Finalizing high-resolution try-on result and verifying size match' }
  ];

  useEffect(() => {
    setActiveStep(3);
    executeTryOnPipeline();
  }, []);

  useEffect(() => {
    if (previousToken.current !== token) {
      activeRequestController.current?.abort();
    }
    previousToken.current = token;
  }, [token]);

  useEffect(() => () => activeRequestController.current?.abort(), []);

  const dataURLtoBlob = (dataurl) => {
    if (!dataurl || !dataurl.startsWith('data:')) return null;
    const arr = dataurl.split(',');
    const mime = arr[0].match(/:(.*?);/)[1];
    const bstr = atob(arr[1]);
    let n = bstr.length;
    const u8arr = new Uint8Array(n);
    while (n--) {
      u8arr[n] = bstr.charCodeAt(n);
    }
    return new Blob([u8arr], { type: mime });
  };

  const executeTryOnPipeline = async () => {
    if (isProcessing) return; // Prevent duplicate concurrent executions

    setErrorMessage(null);
    setCurrentStage(0);

    // 1. LOCAL VALIDATION BEFORE API CALL
    const personImageSrc = capturedImages?.front;
    const garmentImageSrc = selectedProduct?.overlayImage || selectedProduct?.image;

    if (!personImageSrc) {
      setErrorMessage('User photo is missing. Please capture your front-facing photo first.');
      return;
    }

    if (!garmentImageSrc) {
      setErrorMessage('Garment image is missing. Please select or paste a valid garment product link.');
      return;
    }

    const requestToken = token;
    const requestController = new AbortController();
    activeRequestController.current = requestController;
    setIsProcessing(true);

    const timer = setInterval(() => {
      setCurrentStage((prev) => {
        if (prev < stages.length - 1) return prev + 1;
        clearInterval(timer);
        return prev;
      });
    }, 5000);

    let generationSubmitted = false;
    try {
      const targetSize = userMeasurements?.userSize || 'L';

      const payload = {
        productId: selectedProduct?.id || 'sfit_outfit_1',
        preferredSize: targetSize,
        garmentImage: garmentImageSrc,
        garmentName: selectedProduct?.name || 'Casual Shirt',
        category: selectedProduct?.category || selectedProduct?.garmentType || 'upper_body',
        front: dataURLtoBlob(personImageSrc)
      };

      generationSubmitted = true;
      const result = await processTryOn(payload, { signal: requestController.signal });
      clearInterval(timer);
      if (requestController.signal.aborted || requestToken !== currentToken.current) return;

      setIsProcessing(false);

      if (result && result.success && result.angles && result.angles.front && result.angles.front.url) {
        setCurrentStage(stages.length - 1);
        clearCapturedImages();
        setTryOnResult(result);
        setTimeout(() => {
          navigate('/result');
        }, 600);
      } else {
        throw new Error(result?.details || result?.error || result?.message || 'Virtual try-on model returned no output image URL');
      }

    } catch (err) {
      clearInterval(timer);
      if (requestController.signal.aborted || requestToken !== currentToken.current) return;
      setIsProcessing(false);
      console.error('Fitting Pipeline Error:', err);
      if (err.status === 429 && err.retryAfterSeconds > 0) {
        const minutes = Math.floor(err.retryAfterSeconds / 60);
        const seconds = err.retryAfterSeconds % 60;
        setErrorMessage(`You have used all 3 generations. Try again in ${minutes}:${String(seconds).padStart(2, '0')}.`);
      } else {
        setErrorMessage(err.message || 'Virtual try-on generation failed. Please try again.');
      }
    } finally {
      if (generationSubmitted && !requestController.signal.aborted && requestToken === currentToken.current) {
        refreshQuota().catch((quotaError) => console.error('Unable to refresh generation quota:', quotaError));
      }
      if (activeRequestController.current === requestController) {
        activeRequestController.current = null;
      }
    }
  };

  return (
    <motion.div
      initial={{ opacity: 0, scale: 0.98 }}
      animate={{ opacity: 1, scale: 1 }}
      className="max-w-4xl mx-auto px-4 py-8"
    >
      <ProgressStepper activeStep={3} />

      <div className="isolate bg-white p-8 sm:p-12 rounded-3xl border border-[#E8E2D5] text-center relative overflow-hidden shadow-sm">
        <div className="absolute -z-10 top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 w-80 h-80 bg-[#FAF7F2] rounded-full blur-3xl pointer-events-none" />

        <div className="relative w-24 h-24 mx-auto mb-8 flex items-center justify-center">
          <div className="absolute inset-0 rounded-full border-2 border-[#1A1817]/10 animate-ping" />
          <div className="absolute inset-2 rounded-full border border-[#8C6D3F]/30 animate-spin-slow" />
          <div className="w-16 h-16 rounded-full bg-[#1A1817] flex items-center justify-center shadow-md">
            <Cpu className="w-8 h-8 text-[#C59B27] animate-pulse" />
          </div>
        </div>

        <span className="inline-flex items-center gap-2 px-3.5 py-1 rounded-full bg-[#F4EFE6] border border-[#E8E2D5] text-[#6E5228] text-xs font-extrabold uppercase tracking-widest mb-3">
          <Sparkles className="w-3.5 h-3.5 text-[#C59B27]" />
          SFit – AI Virtual Try-On for Clothes
        </span>

        <h2 className="font-serif text-3xl sm:text-4xl font-bold text-[#1A1817] tracking-tight mb-2">
          {requiresPhoto ? 'Photo Capture Required' : errorMessage ? 'Try-On Processing Notice' : 'Generating Neural Virtual Try-On'}
        </h2>
        
        <p className="text-[#6E675F] text-xs sm:text-sm max-w-md mx-auto mb-8 font-medium">
          {requiresPhoto ? 'Capture a clear front-facing photo before starting AI generation.' : errorMessage ? 'Please verify the setup before retrying generation.' : 'Draping photorealistic fabric transfer onto your body pose (~15–30s)...'}
        </p>

        {/* ERROR DISPLAY BOX */}
        {errorMessage ? (
          <div
            role="alert"
            aria-live="polite"
            className="relative z-10 max-w-lg mx-auto p-5 sm:p-6 rounded-2xl bg-[#FFF5F2] border-2 border-[#D98B72] text-left space-y-4 shadow-lg"
          >
            <div className="flex items-center gap-3 text-[#7A2E1A] font-bold text-base">
              <AlertCircle className="w-5 h-5 shrink-0" />
              <span>{requiresPhoto ? 'Front Photo Missing' : requiresProvider ? 'AI Setup Required' : 'Try-On Status'}</span>
            </div>

            <div className="p-4 rounded-xl bg-white border border-[#D98B72] text-sm text-[#3A2118] leading-relaxed break-words">
              {errorMessage}
            </div>

            {requiresProvider ? (
              <div className="rounded-xl border border-[#E8D0C7] bg-[#FFFDFC] p-4 text-sm text-[#3A2118]">
                <div className="flex items-center gap-2 font-bold mb-2">
                  <Key className="w-4 h-4 text-[#8C6D3F]" />
                  Configure Hugging Face
                </div>
                <p className="leading-relaxed">
                  Save a Hugging Face token in the admin page or set <code className="font-mono font-bold">HF_TOKEN</code> in the backend environment.
                </p>
              </div>
            ) : null}

            <div className="pt-2 flex flex-wrap gap-2">
              {!requiresPhoto ? (
                <button
                  onClick={executeTryOnPipeline}
                  disabled={isProcessing}
                  className="px-4 py-2.5 rounded-full bg-[#1A1817] hover:bg-[#2D2A26] text-white text-xs font-bold flex items-center gap-2 shadow-sm disabled:opacity-50"
                >
                  <RefreshCw className={`w-4 h-4 text-[#C59B27] ${isProcessing ? 'animate-spin' : ''}`} />
                  {isProcessing ? 'Processing...' : 'Retry AI Try-On'}
                </button>
              ) : null}
              <button
                onClick={() => navigate('/capture')}
                className={`px-4 py-2.5 rounded-full text-xs font-bold flex items-center gap-2 ${
                  requiresPhoto
                    ? 'bg-[#1A1817] hover:bg-[#2D2A26] text-white shadow-sm'
                    : 'bg-[#FAF7F2] hover:bg-[#F4EFE6] text-[#1A1817] border border-[#E8E2D5]'
                }`}
              >
                <ArrowLeft className="w-4 h-4" /> Back to Studio Capture
              </button>
              <button
                onClick={() => navigate('/')}
                className="px-4 py-2.5 rounded-full bg-[#F4EFE6] hover:bg-[#E8E2D5] text-[#6E5228] text-xs font-bold flex items-center gap-2"
              >
                <ShoppingBag className="w-4 h-4" /> Select Garment
              </button>
            </div>
          </div>
        ) : (
          <div className="max-w-lg mx-auto space-y-3 text-left">
            {stages.map((stg, idx) => {
              const isDone = idx < currentStage;
              const isCurrent = idx === currentStage;

              return (
                <div
                  key={idx}
                  className={`p-4 rounded-2xl border transition-all duration-300 flex items-start gap-4 ${
                    isDone
                      ? 'bg-[#FAF7F2] border-[#E8E2D5] text-[#2D2A26]'
                      : isCurrent
                      ? 'bg-white border-[#1A1817] ring-1 ring-[#1A1817]/20 text-[#1A1817] shadow-sm'
                      : 'bg-[#FAF8F5]/60 border-[#E8E2D5] text-[#6E675F]'
                  }`}
                >
                  <div className="mt-0.5">
                    {isDone ? (
                      <CheckCircle2 className="w-5 h-5 text-[#6E5228]" />
                    ) : isCurrent ? (
                      <Loader2 className="w-5 h-5 text-[#1A1817] animate-spin" />
                    ) : (
                      <div className="w-5 h-5 rounded-full border border-[#E8E2D5] text-[10px] font-bold flex items-center justify-center text-[#6E675F]">
                        {idx + 1}
                      </div>
                    )}
                  </div>

                  <div>
                    <h4 className="text-sm font-bold">{stg.title}</h4>
                    <p className="text-xs text-[#6E675F] mt-0.5">{stg.desc}</p>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </motion.div>
  );
}
