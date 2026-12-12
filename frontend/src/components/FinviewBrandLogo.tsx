import React from 'react';

interface FinviewBrandLogoProps {
  className?: string;
  imgClassName?: string;
}

/**
 * Renders the official complete FINVIEW Slate + Copper brand logo
 * (emblem, wordmark, and "FINANCIAL DECISION INTELLIGENCE PLATFORM" tagline)
 * without cropping or altering the original proportions.
 */
export const FinviewBrandLogo: React.FC<FinviewBrandLogoProps> = ({
  className = '',
  imgClassName = 'h-9 sm:h-10 w-auto',
}) => {
  return (
    <span
      className={`inline-flex items-center rounded-lg bg-[#FAF7F5] border border-[#B87333]/35 px-2 py-1 shadow-sm ${className}`.trim()}
    >
      <img
        src="/finview-logo.png"
        alt="FINVIEW – Financial Decision Intelligence Platform"
        className={`${imgClassName} object-contain block select-none`.trim()}
      />
    </span>
  );
};
