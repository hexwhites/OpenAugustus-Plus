package net.augustus.utils.crypto;

import java.io.InputStream;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

public class CustomBase64Decoder {
   public static final CustomBase64Decoder RFC4648_URLSAFE;
   private final boolean isMIME;
   public static final CustomBase64Decoder RFC4648;
   public static final CustomBase64Decoder RFC2045;
   private final boolean isURL;
   private static final int[] fromBase64 = new int[256];
   private static final int[] fromBase64URL;

   static {
      Arrays.fill(fromBase64, -1);
      int n = 0;

      while (n < CustomBase64Encoder.getToBase64().length) {
         fromBase64[CustomBase64Encoder.getToBase64()[n]] = n++;
      }

      fromBase64[61] = -2;
      fromBase64URL = new int[256];
      Arrays.fill(fromBase64URL, -1);
      n = 0;

      while (n < CustomBase64Encoder.getToBase64URL().length) {
         fromBase64URL[CustomBase64Encoder.getToBase64URL()[n]] = n++;
      }

      fromBase64URL[61] = -2;
      RFC4648 = new CustomBase64Decoder(false, false);
      RFC4648_URLSAFE = new CustomBase64Decoder(true, false);
      RFC2045 = new CustomBase64Decoder(false, true);
   }

   private CustomBase64Decoder(boolean flag, boolean flag2) {
      this.isURL = flag;
      this.isMIME = flag2;
   }

   public ByteBuffer decode3(ByteBuffer buf) {
      int n = buf.position();

      try {
         byte[] bytes;
         int n2;
         int n3;
         if (buf.hasArray()) {
            bytes = buf.array();
            n2 = buf.arrayOffset() + buf.position();
            n3 = buf.arrayOffset() + buf.limit();
            ((Buffer)buf).position(buf.limit());
         } else {
            bytes = new byte[buf.remaining()];
            buf.get(bytes);
            n2 = 0;
            n3 = bytes.length;
         }

         byte[] bytes2 = new byte[this.outLength(bytes, n2, n3)];
         return ByteBuffer.wrap(bytes2, 0, this.decode0(bytes, n2, n3, bytes2));
      } catch (IllegalArgumentException e) {
         ((Buffer)buf).position(n);
         throw e;
      }
   }

   public byte[] decode2(String str) {
      return this.decode(str.getBytes(StandardCharsets.ISO_8859_1));
   }

   public static int[] getFromBase64() {
      return fromBase64;
   }

   public byte[] decode(byte[] bytes) {
      Object obj = null;
      int n = 0;
      CustomBase64Decoder customBase64Decoder = this;
      obj = new byte[customBase64Decoder.outLength(bytes, (byte)0, bytes.length)];
      customBase64Decoder = this;
      n = customBase64Decoder.decode0(bytes, (byte)0, bytes.length, (byte[])obj);
      if (n != ((byte[])obj).length) {
         obj = Arrays.copyOf((byte[])obj, n);
      }

      return (byte[])obj;
   }

   private int outLength(byte[] bytes, int n, int n2) {
      int[] ints = this.isURL ? fromBase64URL : fromBase64;
      int n3 = 0;
      int n4 = n2 - n;
      if (n4 == 0) {
         return 0;
      } else if (n4 < 2) {
         if (this.isMIME && ints[0] == -1) {
            return 0;
         } else {
            throw new IllegalArgumentException("Input byte[] should at least have 2 bytes for base64 bytes");
         }
      } else {
         if (this.isMIME) {
            int n5 = 0;

            while (n < n2) {
               int n6 = bytes[n++] & 255;
               if (n6 == 61) {
                  n4 -= n2 - n + 1;
                  break;
               }

               if ((n6 = ints[n6]) == -1) {
                  n5++;
               }
            }

            n4 -= n5;
         } else if (bytes[n2 - 1] == 61) {
            n3++;
            if (bytes[n2 - 2] == 61) {
               n3++;
            }
         }

         if (n3 == 0 && (n4 & 3) != 0) {
            n3 = 4 - (n4 & 3);
         }

         return 3 * ((n4 + 3) / 4) - n3;
      }
   }

   public int decode(byte[] bytes, byte[] bytes2) {
      int n = 0;
      CustomBase64Decoder customBase64Decoder = this;
      n = customBase64Decoder.outLength(bytes, (byte)0, bytes.length);
      if (bytes2.length >= n) {
         customBase64Decoder = this;
         return customBase64Decoder.decode0(bytes, (byte)0, bytes.length, bytes2);
      } else {
         throw new IllegalArgumentException("Output byte array is too small for decoding all input bytes");
      }
   }

   private int decode0(byte[] bytes, int n, int n2, byte[] bytes2) {
      int[] ints = this.isURL ? fromBase64URL : fromBase64;
      int n3 = 0;
      int n4 = 0;
      byte b = 18;

      while (n < n2) {
         int n5 = bytes[n++] & 255;
         if ((n5 = ints[n5]) >= 0) {
            n4 |= n5 << b;
            b -= 6;
            if (b < 0) {
               bytes2[n3++] = (byte)(n4 >> 16);
               bytes2[n3++] = (byte)(n4 >> 8);
               bytes2[n3++] = (byte)n4;
               b = 18;
               n4 = 0;
            }
         } else {
            if (n5 == -2) {
               if (b == 6 && (n == n2 || bytes[n++] != 61) || b == 18) {
                  throw new IllegalArgumentException("Input byte array has wrong 4-byte ending unit");
               }
               break;
            }

            if (!this.isMIME) {
               throw new IllegalArgumentException("Illegal base64 character " + Integer.toString(bytes[n - 1], 16));
            }
         }
      }

      if (b == 6) {
         bytes2[n3++] = (byte)(n4 >> 16);
      } else if (b == 0) {
         bytes2[n3++] = (byte)(n4 >> 16);
         bytes2[n3++] = (byte)(n4 >> 8);
      } else if (b == 12) {
         throw new IllegalArgumentException("Last unit does not have enough valid bits");
      }

      while (n < n2) {
         if (!this.isMIME || ints[bytes[n++]] >= 0) {
            throw new IllegalArgumentException("Input byte array has incorrect ending byte at " + n);
         }
      }

      return n3;
   }

   public InputStream wrap(InputStream in) {
      Objects.requireNonNull(in);
      int[] ints = this.isURL ? fromBase64URL : fromBase64;
      boolean isMIME2 = this.isMIME;
      return new CustomBase64InputStream(in, ints, isMIME2);
   }

}
