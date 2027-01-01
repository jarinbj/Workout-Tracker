import { describe, expect, it } from 'vitest';
import {
  MAX_INT32,
  parsePositiveInt32,
  parseWholeNumber,
  validatePositiveInt32,
} from './validation';

describe('validation helpers', () => {
  describe('parseWholeNumber', () => {
    it('parses non-negative base-10 whole numbers with trimming', () => {
      expect(parseWholeNumber('0')).toBe(0);
      expect(parseWholeNumber('42')).toBe(42);
      expect(parseWholeNumber('  125  ')).toBe(125);
    });

    it('rejects empty, signed, decimal, scientific notation, and unsafe values', () => {
      expect(parseWholeNumber('')).toBeNull();
      expect(parseWholeNumber('   ')).toBeNull();
      expect(parseWholeNumber('-1')).toBeNull();
      expect(parseWholeNumber('+1')).toBeNull();
      expect(parseWholeNumber('1.0')).toBeNull();
      expect(parseWholeNumber('1e2')).toBeNull();
      expect(parseWholeNumber('999999999999999999999')).toBeNull();
    });
  });

  describe('parsePositiveInt32', () => {
    it('accepts 1 through MAX_INT32', () => {
      expect(parsePositiveInt32('1')).toBe(1);
      expect(parsePositiveInt32(String(MAX_INT32))).toBe(MAX_INT32);
    });

    it('rejects 0, decimals, scientific notation, and int32 overflow', () => {
      expect(parsePositiveInt32('0')).toBeNull();
      expect(parsePositiveInt32('1.0')).toBeNull();
      expect(parsePositiveInt32('1e2')).toBeNull();
      expect(parsePositiveInt32(String(MAX_INT32 + 1))).toBeNull();
      expect(parsePositiveInt32('9999999999')).toBeNull();
    });
  });

  describe('validatePositiveInt32', () => {
    it('returns parsed value for valid positive int32 inputs', () => {
      expect(validatePositiveInt32('5', 'Rotation order')).toEqual({
        value: 5,
      });
      expect(validatePositiveInt32('2147483647', 'Rotation order')).toEqual({
        value: MAX_INT32,
      });
    });

    it('returns tailored errors for format vs. upper-bound violations', () => {
      expect(validatePositiveInt32('9999999999', 'Rotation order')).toEqual({
        error: 'Rotation order must be 2,147,483,647 or less.',
      });
      expect(validatePositiveInt32('1e2', 'Rotation order')).toEqual({
        error: 'Rotation order must be a positive whole number.',
      });
      expect(validatePositiveInt32('1.0', 'Rotation order')).toEqual({
        error: 'Rotation order must be a positive whole number.',
      });
      expect(validatePositiveInt32('0', 'Rotation order')).toEqual({
        error: 'Rotation order must be a positive whole number.',
      });
      expect(validatePositiveInt32('', 'Rotation order')).toEqual({
        error: 'Rotation order must be a positive whole number.',
      });
    });
  });
});
