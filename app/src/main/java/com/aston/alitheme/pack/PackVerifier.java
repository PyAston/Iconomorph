
package com.aston.alitheme.pack;


import android.util.Log;

import com.android.apksig.ApkVerifier;

import java.io.File;

public class PackVerifier
{
    private static final String TAG = "IconPackVerify";

    public static boolean verify(File apk) throws Exception
    {
        ApkVerifier verifier;
        ApkVerifier.Result result;

        verifier = new ApkVerifier.Builder(apk).build();
        result = verifier.verify();

        Log.i(TAG, "Verified: " + result.isVerified());
        Log.i(TAG, "V1: " + result.isVerifiedUsingV1Scheme());
        Log.i(TAG, "V2: " + result.isVerifiedUsingV2Scheme());
        Log.i(TAG, "V3: " + result.isVerifiedUsingV3Scheme());

        for (ApkVerifier.IssueWithParams error : result.getErrors())
        {
            Log.e(TAG, error.toString());
        }

        for (ApkVerifier.IssueWithParams warning : result.getWarnings())
        {
            Log.w(TAG, warning.toString());
        }

        return result.isVerified();
    }
}
